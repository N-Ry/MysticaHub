package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.websocket.MinecraftLogHandler;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 本物の Minecraft の代わりに、決まったログを出して終わるだけのプロセスを動かす */
class MinecraftServerServiceTest {
    private static final String READY = "[12:00:00] [Server thread/INFO]: Done (1.0s)! For help";
    private static final String CRASH = "[12:00:01] [Server thread/ERROR]: Encountered an unexpected exception";
    private static final String CHAT = "[12:00:01] [Server thread/INFO]: <steve> ]: Encountered an unexpected exception";
    private static final String FAKE_SERVER = """
            public class Fake {
                public static void main(String[] args) throws Exception {
                    for (int i = 2; i < args.length; i++) System.out.println(args[i]);
                    if (args[1].equals("wait")) System.in.read();
                    System.exit(Integer.parseInt(args[0]));
                }
            }
            """;

    @TempDir
    Path temp;

    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    @Test
    void notifiesUnexpectedEnd() throws Exception {
        assertNotified(1, run("1", "exit", READY));
        assertNotified(1, run("0", "exit", READY, CRASH));
        assertNotified(1, run("0", "exit")); // 起動し終える前に終わった
    }

    @Test
    void ignoresNormalStop() throws Exception {
        assertNotified(0, run("0", "exit", READY, CHAT)); // ゲーム内の /stop

        // コンソールに打った stop と、停止ボタン
        MinecraftServerService server = start("1", "wait", READY);
        awaitStatus(server, "ONLINE");
        assertTrue(server.sendCommand("/stop"));
        assertNotified(0, server);

        server = start("1", "wait", READY);
        awaitStatus(server, "ONLINE");
        assertTrue(server.stop());
        assertNotified(0, server);
    }

    private void assertNotified(int times, MinecraftServerService server) throws Exception {
        awaitStatus(server, "OFFLINE");
        Thread.sleep(200); // ログを読み終えるまで待つ
        verify(events, times(times)).publishEvent(NotificationEvent.ofServer(NotificationType.SERVER_CRASHED, null));
        verify(events, times(times)).publishEvent(any(Object.class));
        clearInvocations(events);
    }

    private MinecraftServerService run(String... args) throws Exception {
        MinecraftServerService server = start(args);
        awaitStatus(server, "OFFLINE");
        return server;
    }

    private MinecraftServerService start(String... args) throws Exception {
        Path file = temp.resolve("Fake.java");
        Files.writeString(file, FAKE_SERVER);

        ServerJarStore jars = mock(ServerJarStore.class);
        when(jars.dir()).thenReturn(temp.resolve("servers"));
        MinecraftServerService server = new MinecraftServerService(mock(MinecraftLogHandler.class), events, jars) {
            @Override
            List<String> startCommand() {
                List<String> command = new ArrayList<>(List.of(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(), file.toString()));
                command.addAll(List.of(args));
                return command;
            }
        };
        ReflectionTestUtils.setField(server, "DATA_PATH", temp.toString());
        assertTrue(server.startProcess());
        return server;
    }

    private static void awaitStatus(MinecraftServerService server, String status) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (!server.getDetailedStatus().equals(status)) {
            assertTrue(System.nanoTime() < deadline, "状態が変わりません: " + status);
            Thread.sleep(10);
        }
    }
}
