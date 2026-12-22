package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.websocket.MinecraftLogHandler;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.sun.management.OperatingSystemMXBean;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

@Service
public class MinecraftServerService {
    /** ワールドの保存が終わるまで待つ時間。過ぎても強制終了はしない（保存中に止めると壊れるため） */
    static final Duration STOP_TIMEOUT = Duration.ofMinutes(5);
    private static final Duration SAVE_TIMEOUT = Duration.ofMinutes(5);

    // チャット（"<名前> ..."）の文言に反応しないよう、ログの見出し直後だけを見る
    private static final Pattern READY_LOG = Pattern.compile("^\\[[^<>]*]: Done \\(.*");
    private static final Pattern SAVED_LOG = Pattern.compile("^\\[[^<>]*]: Saved the game.*");

    // 例外で落ちたときも終了コードが 0 になることがあるため、ログでも見分ける
    private static final Pattern CRASH_LOG = Pattern.compile("^\\[[^<>]*]: Encountered an unexpected exception.*");
    // バックアップ・復元中に実行されると、コピー中のファイルが書き換わるコマンド
    private static final Set<String> BLOCKED_IN_MAINTENANCE = Set.of("stop", "save-on", "save-off", "save-all");

    private final MinecraftLogHandler logHandler;
    private final ApplicationEventPublisher events;
    private final ServerJarStore jars;

    @Value("${minecraft.data.path}")
    private String DATA_PATH;

    private volatile String currentStatus = "OFFLINE";
    private volatile Process serverProcess;
    /** 停止を頼んだプロセス。終了しても異常とはみなさない */
    private volatile Process stoppingProcess;
    private volatile CompletableFuture<Void> savedSignal;
    private boolean maintenance = false;
    private boolean shuttingDown = false;

    public MinecraftServerService(MinecraftLogHandler logHandler, ApplicationEventPublisher events, ServerJarStore jars) {
        this.logHandler = logHandler;
        this.events = events;
        this.jars = jars;
    }

    public boolean isServerRunning() {
        if (isManagedProcessAlive()) {
            return true;
        }

        return ProcessHandle.allProcesses().anyMatch(p -> {
            String cmd = p.info().commandLine().orElse("");

            // server.jar は、本体を 1 つだけ直接指定していたころの名前
            return cmd.contains("java") && (cmd.contains("server.jar") || cmd.contains(jars.dir().toString()));
        });
    }

    /** 管理しているプロセスの ID。動いていなければ -1。起動し直したかを見分けるのに使う */
    public long runningProcessId() {
        Process process = serverProcess;
        return process != null && process.isAlive() ? process.pid() : -1;
    }

    private boolean isManagedProcessAlive() {
        Process process = serverProcess;
        return process != null && process.isAlive();
    }

    // ===== 利用者の操作 =====

    public synchronized boolean run() {
        return !maintenance && startProcess();
    }

    /** 停止を依頼する。保存に時間がかかるため完了は待たず、状態は STOPPING になる */
    public synchronized boolean stop() {
        if (maintenance || "STOPPING".equals(currentStatus) || !requestStop()) {
            return false;
        }

        Process process = serverProcess;
        Thread.ofVirtual().start(() -> {
            try {
                if (!process.waitFor(STOP_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                    log("停止に時間がかかっています。データを守るため強制終了はしていません。");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        return true;
    }

    public synchronized boolean sendCommand(String command) {
        String name = command.trim().replaceFirst("^/", "").split("\\s+")[0].toLowerCase(Locale.ROOT);

        name = name.replaceFirst("^minecraft:", "");
        if (maintenance && BLOCKED_IN_MAINTENANCE.contains(name)) {
            return false;
        }
        if (name.equals("stop")) stoppingProcess = serverProcess;
        return writeCommand(command);
    }

    // ===== バックアップ・復元用。この間、利用者による起動・停止は受け付けない =====

    synchronized boolean beginMaintenance() {
        if (maintenance || shuttingDown) return false;
        maintenance = true;
        return true;
    }

    synchronized void endMaintenance() {
        maintenance = false;
    }

    /** 自動保存を止め、未保存の変更をすべてファイルに書き出す */
    void pauseSaving() throws IOException, InterruptedException {
        CompletableFuture<Void> saved = new CompletableFuture<>();
        savedSignal = saved;
        try {
            if (!writeCommand("save-off") || !writeCommand("save-all flush")) {
                throw new IOException("サーバーにコマンドを送信できません");
            }
            saved.get(SAVE_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("ワールドの保存が完了しませんでした", e);
        } finally {
            savedSignal = null;
        }
    }

    void resumeSaving() {
        writeCommand("save-on");
    }

    /** 停止して、プロセスが終わるまで待つ。時間内に終わらなければ false（強制終了はしない） */
    boolean stopAndWait() throws InterruptedException {
        Process process = serverProcess;

        if (process != null && process.isAlive()) {
            if (!"STOPPING".equals(currentStatus) && !requestStop()) return false;
            if (!process.waitFor(STOP_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) return false;
        }
        return !isServerRunning();
    }

    synchronized boolean startProcess() {
        if (shuttingDown || isServerRunning()) return false;

        try {
            ProcessBuilder pb = new ProcessBuilder(startCommand());
            pb.directory(new File(DATA_PATH));
            pb.redirectErrorStream(true);

            Process process = pb.start();
            serverProcess = process;
            currentStatus = "STARTING";

            // 非同期スレッドでログを監視
            Thread logThread = new Thread(() -> watchLog(process), "minecraft-log");
            logThread.setDaemon(true);
            logThread.start();

            return true;
        } catch (IOException e) {
            e.printStackTrace();
            currentStatus = "OFFLINE";
            return false;
        }
    }

    List<String> startCommand() throws IOException {
        Path jar = jars.current();
        if (jar == null) throw new IOException("Minecraft の本体が選ばれていません");
        return List.of(
                "java",
                "--enable-native-access=ALL-UNNAMED",
                "-Xmx7G",
                "-Xms4G",
                "-jar",
                jar.toString(),
                "nogui"
        );
    }

    void log(String message) {
        logHandler.broadcastLog("[System] " + message);
    }

    private void watchLog(Process process) {
        boolean ready = false;
        boolean crashed = false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println(line);
                logHandler.broadcastLog(line);

                if ("STARTING".equals(currentStatus) && READY_LOG.matcher(line).matches()) {
                    currentStatus = "ONLINE";
                    ready = true;
                }
                if (CRASH_LOG.matcher(line).matches()) crashed = true;

                CompletableFuture<Void> saved = savedSignal;
                if (saved != null && SAVED_LOG.matcher(line).matches()) {
                    saved.complete(null);
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            CompletableFuture<Void> saved = savedSignal;
            if (saved != null) {
                saved.completeExceptionally(new IOException("サーバーが終了しました"));
            }
        }
        notifyIfCrashed(process, !ready || crashed);
    }

    /**
     * ゲーム内の /stop による終了は、終了コードが 0 になるため異常とはみなさない。
     *
     * @param failed 起動し終える前に終わったか、落ちたことがログに出ていた
     */
    private void notifyIfCrashed(Process process, boolean failed) {
        try {
            int exitCode = process.waitFor();
            if (process == stoppingProcess || isShuttingDown() || (exitCode == 0 && !failed)) return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        log("サーバーが異常終了しました。");
        events.publishEvent(NotificationEvent.ofServer(NotificationType.SERVER_CRASHED, null));
    }

    synchronized boolean isShuttingDown() {
        return shuttingDown;
    }

    private synchronized boolean requestStop() {
        if (!writeCommand("stop")) return false;
        stoppingProcess = serverProcess;
        currentStatus = "STOPPING";
        return true;
    }

    private synchronized boolean writeCommand(String command) {
        if (!isManagedProcessAlive()) {
            return false;
        }

        try {
            serverProcess.getOutputStream().write((command + "\n").getBytes(StandardCharsets.UTF_8));
            serverProcess.getOutputStream().flush(); // 即座に反映させる
            return true;
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }

    /** バックエンドの終了時（再デプロイなど）に、Minecraft を保存してから止める */
    @PreDestroy
    void shutdown() throws InterruptedException {
        synchronized (this) {
            shuttingDown = true;
        }
        if (isManagedProcessAlive() && !stopAndWait()) {
            System.err.println("Minecraft server did not stop in time.");
        }
    }

    public Map<String, Object> getServerMetrics() {
        OperatingSystemMXBean osBean = ManagementFactory.getPlatformMXBean(
                OperatingSystemMXBean.class
        );

        // CPU Usage
        double cpuLoad = osBean.getCpuLoad();
        int cpuPercent = (cpuLoad < 0) ? 0 : (int) (cpuLoad * 100);

        // RAM Usage
        long totalRam = osBean.getTotalMemorySize();
        long freeRam = osBean.getFreeMemorySize();
        long usedRam = totalRam - freeRam;

        double totalGb = totalRam / (1024.0 * 1024 * 1024);
        double usedGb = usedRam / (1024.0 * 1024 * 1024);

        Map<String, Object> metrics = new HashMap<>();
        metrics.put("cpu", cpuPercent);
        metrics.put("ramUsed", String.format("%.1f", usedGb));
        metrics.put("ramTotal", String.format("%.1f", totalGb));

        return metrics;
    }

    public String getDetailedStatus() {
        // "STARTING"、"ONLINE"、"STOPPING" のいずれか。プロセスが無ければ "OFFLINE"
        return isManagedProcessAlive() ? currentStatus : "OFFLINE";
    }

    public List<String> getLatestLogs(int maxLines) {
        Path logPath = Paths.get(DATA_PATH, "logs", "latest.log");

        if (!Files.exists(logPath)) {
            return List.of("[System] 過去のログファイルが見つかりません。");
        }

        try {
            List<String> allLines = Files.readAllLines(logPath, StandardCharsets.UTF_8);

            if (allLines.size() > maxLines) {
                return allLines.subList(allLines.size() - maxLines, allLines.size());
            }
            return allLines;

        } catch (Exception e) {
            e.printStackTrace();
            return List.of("[System] ログファイルの読み込みに失敗しました。");
        }
    }
}
