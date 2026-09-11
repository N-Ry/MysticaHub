package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.websocket.MinecraftLogHandler;
import com.sun.management.OperatingSystemMXBean;
import org.springframework.beans.factory.annotation.Value;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class MinecraftServerService {
    private final MinecraftLogHandler logHandler;

    @Value("${minecraft.server.path}")
    private String SERVER_PATH;

    @Value("${minecraft.data.path}")
    private  String DATA_PATH;

    private String currentStatus = "OFFLINE";
    private Process serverProcess;

    public MinecraftServerService(MinecraftLogHandler logHandler) {
        this.logHandler = logHandler;
    }

    public boolean isServerRunning() {
        if (serverProcess != null && serverProcess.isAlive()) {
            return true;
        }

        return ProcessHandle.allProcesses().anyMatch(p -> {
            String cmd = p.info().commandLine().orElse("");

            return cmd.contains("java") && cmd.contains("server.jar");
        });
    }

    public synchronized boolean run() {
        if (isServerRunning()) return false;

        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "java",
                    "--enable-native-access=ALL-UNNAMED",
                    "-Xmx7G",
                    "-Xms4G",
                    "-jar",
                    SERVER_PATH,
                    "nogui"
            );
            pb.directory(new File(DATA_PATH));
            pb.redirectErrorStream(true);

            serverProcess = pb.start();
            currentStatus = "STARTING";

            // 非同期スレッドでログを監視
            BufferedReader reader = new BufferedReader(new InputStreamReader(serverProcess.getInputStream(), StandardCharsets.UTF_8));
            new Thread(() -> {
                String line;
                try {
                    while ((line = reader.readLine()) != null) {
                        System.out.println(line);
                        logHandler.broadcastLog(line);

                        // ログに "Done" が含まれているかを検知
                        if (line.contains("Done") || line.contains("For help, type")) {
                            currentStatus = "ONLINE";
                        }
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                } finally {
                    // プロセスが終了したらオフラインに戻す
                    currentStatus = "OFFLINE";
                    serverProcess = null;
                }
            }).start();

            return true;
        } catch (IOException e) {
            e.printStackTrace();
            currentStatus = "OFFLINE";
            return false;
        }
    }

    public synchronized boolean stop() {
        final long TIME_OUT = 10;

        if (!isServerRunning()) {
            return false;
        }
        try {
            serverProcess.getOutputStream().write("stop\n".getBytes());
            serverProcess.getOutputStream().flush();

            boolean finished = serverProcess.waitFor(TIME_OUT, TimeUnit.SECONDS);
            if (!finished) {
                serverProcess.destroyForcibly();
            }

            serverProcess = null;

            return true;
        } catch (Exception e) {
            e.printStackTrace();

            if (serverProcess != null) {
                serverProcess.destroyForcibly();
                serverProcess = null;
            }

            return false;
        }
    }

    public synchronized boolean sendCommand(String command) {
        if (!isServerRunning() || serverProcess == null) {
            return false;
        }

        try {
            String commandWithNewline = command + "\n";
            serverProcess.getOutputStream().write(commandWithNewline.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            serverProcess.getOutputStream().flush(); // 即座に反映させる
            return true;

        } catch (java.io.IOException e) {
            e.printStackTrace();
            return false;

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
        if (serverProcess == null || !serverProcess.isAlive()) {
            return "OFFLINE";
        }
        return currentStatus; // "STARTING" または "ONLINE" が返る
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
