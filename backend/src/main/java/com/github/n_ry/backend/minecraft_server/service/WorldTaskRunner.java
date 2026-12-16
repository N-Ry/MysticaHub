package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperationResult;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/** ワールドに関わる処理を 1 つずつ実行する。実行中は、利用者による起動・停止も受け付けない */
@Component
public class WorldTaskRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldTaskRunner.class);

    /** 失敗したら管理者に知らせる処理。ほかは、始めた人の画面や申請ごとの通知で分かる */
    private static final Map<WorldOperation, NotificationType> FAILURE_TYPES = Map.of(
            WorldOperation.RESTORE, NotificationType.RESTORE_FAILED,
            WorldOperation.MERGE, NotificationType.MERGE_FAILED,
            WorldOperation.REVERT, NotificationType.REVERT_FAILED,
            WorldOperation.OVERRIDE, NotificationType.OVERRIDE_FAILED
    );

    public interface Task {
        void run() throws Exception;
    }

    private final MinecraftServerService server;
    private final ApplicationEventPublisher events;

    /** 停止する前に、参加者へ知らせてから待つ時間 */
    Duration stopNotice = Duration.ofSeconds(10);

    private volatile WorldOperation operation = WorldOperation.NONE;
    private volatile WorldOperationResult lastResult;

    public WorldTaskRunner(MinecraftServerService server, ApplicationEventPublisher events) {
        this.server = server;
        this.events = events;
    }

    public WorldOperation getOperation() {
        return operation;
    }

    public WorldOperationResult getLastResult() {
        return lastResult;
    }

    /** 時間のかかる処理を裏で始める。結果は getLastResult で分かる */
    public void start(WorldOperation kind, Task task) {
        lock();

        String status = server.getDetailedStatus();
        if (status.equals("STARTING") || status.equals("STOPPING")) {
            server.endMaintenance();
            throw busy();
        }

        operation = kind;
        Thread.ofPlatform().daemon().name("world-" + kind.name().toLowerCase()).start(() -> {
            WorldErrorCode error = null;
            try {
                task.run();
            } catch (Throwable e) {
                LOGGER.error("{} failed", kind, e);
                error = codeOf(e);
            } finally {
                lastResult = new WorldOperationResult(kind, error, Instant.now());
                operation = WorldOperation.NONE;
                server.endMaintenance();
            }
            notifyFailure(kind, error);
        });
    }

    private void notifyFailure(WorldOperation kind, WorldErrorCode error) {
        NotificationType type = FAILURE_TYPES.get(kind);
        // 競合は異常ではなく、承認待ちに戻ったことを別に知らせている
        if (error == null || type == null || error == WorldErrorCode.CONFLICT) return;
        events.publishEvent(NotificationEvent.ofServer(type, error));
    }

    public static WorldErrorCode codeOf(Throwable error) {
        return error instanceof WorldTaskException e ? e.getCode() : WorldErrorCode.FAILED;
    }

    /** すぐ終わる処理を、他の処理と重ならないように実行する */
    public <T> T runExclusively(ThrowingSupplier<T> task) throws IOException {
        lock();
        try {
            return task.get();
        } finally {
            server.endMaintenance();
        }
    }

    public interface ThrowingSupplier<T> {
        T get() throws IOException;
    }

    /** 稼働中なら自動保存を止めて書き出し、ワールドのファイルが変わらない間に実行する */
    public void whileSavingPaused(Task task) throws Exception {
        boolean online = server.getDetailedStatus().equals("ONLINE");

        // 管理外で動いているサーバーは保存を止められず、壊れたコピーになる
        if (!online && server.isServerRunning()) throw busy();

        try {
            if (online) server.pauseSaving();
            task.run();

            // 途中で止まった場合、終了時の保存とコピーが重なった可能性がある
            if (online && !server.getDetailedStatus().equals("ONLINE")) {
                throw new IOException("処理中にサーバーが停止しました");
            }
        } finally {
            if (online) server.resumeSaving();
        }
    }

    /** サーバーを止めて実行し、稼働中だった場合は起動し直す（失敗したときも） */
    public void whileStopped(String reason, Task task) throws Exception {
        boolean wasRunning = !server.getDetailedStatus().equals("OFFLINE");

        if (wasRunning) {
            server.sendCommand("say " + reason + "ため、まもなくサーバーを停止します");
            Thread.sleep(stopNotice);
        }
        if (!server.stopAndWait()) {
            throw new WorldTaskException(WorldErrorCode.STOP_TIMEOUT, "サーバーが停止しませんでした");
        }

        try {
            task.run();
        } finally {
            // バックエンドの終了中は、起動し直さないのが正しい
            if (wasRunning && !server.startProcess() && !server.isShuttingDown()) {
                LOGGER.error("サーバーを起動し直せませんでした");
                events.publishEvent(NotificationEvent.ofServer(NotificationType.SERVER_RESTART_FAILED, null));
            }
        }
    }

    public void log(String message) {
        server.log(message);
    }

    public static void requireSpace(Path dir, long required) throws IOException {
        // 稼働中のサーバーが書き込む分として 1 割の余裕を残す
        if (Files.getFileStore(dir).getUsableSpace() < required + required / 10) {
            throw new WorldTaskException(WorldErrorCode.NO_SPACE, "ディスクの空き容量が足りません");
        }
    }

    private void lock() {
        if (!server.beginMaintenance()) throw busy();
    }

    static WorldTaskException busy() {
        return new WorldTaskException(WorldErrorCode.BUSY, "サーバーが起動・停止の途中か、別の処理を実行中です");
    }
}
