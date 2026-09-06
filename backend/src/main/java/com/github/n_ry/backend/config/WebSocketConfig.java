package com.github.n_ry.backend.config;

import com.github.n_ry.backend.minecraft_server.websocket.MinecraftLogHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final MinecraftLogHandler logHandler;

    public WebSocketConfig(MinecraftLogHandler logHandler) {
        this.logHandler = logHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // フロントエンドからのアクセスを許可するエンドポイントを設定
        registry.addHandler(logHandler, "/ws/minecraft/console").setAllowedOrigins("*");
    }
}
