package com.github.n_ry.backend.minecraft_server.websocket;

import com.github.n_ry.backend.user.service.UserLockedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MinecraftLogHandlerTest {
    @Test
    void disconnectsOnlyTheLockedUser() throws Exception {
        MinecraftLogHandler handler = new MinecraftLogHandler();
        WebSocketSession locked = connect(handler, "locked@example.com");
        WebSocketSession other = connect(handler, "other@example.com");

        handler.disconnectLockedUser(new UserLockedEvent("locked@example.com"));

        verify(locked).close(CloseStatus.POLICY_VIOLATION);
        verify(other, never()).close(any());
    }

    private static WebSocketSession connect(MinecraftLogHandler handler, String email) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getPrincipal()).thenReturn(() -> email);
        handler.afterConnectionEstablished(session);
        return session;
    }
}
