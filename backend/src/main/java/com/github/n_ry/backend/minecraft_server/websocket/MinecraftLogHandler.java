package com.github.n_ry.backend.minecraft_server.websocket;

import com.github.n_ry.backend.user.service.UserLockedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.security.Principal;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class MinecraftLogHandler extends TextWebSocketHandler {
    private final CopyOnWriteArrayList<WebSocketSession> sessions = new CopyOnWriteArrayList<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    /** 接続済みの WebSocket にはリクエストごとの確認が効かないため、ロックされたら切断する */
    @TransactionalEventListener
    public void disconnectLockedUser(UserLockedEvent event) {
        for (WebSocketSession session : sessions) {
            Principal principal = session.getPrincipal();
            if (principal == null || !event.email().equals(principal.getName())) continue;

            try {
                session.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    // 複数のスレッドから同じセッションへ同時に送ると例外になるため、1 件ずつ送る
    public synchronized void broadcastLog(String logMessage) {
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(new TextMessage(logMessage));
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }
}
