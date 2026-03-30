package com.ghostdeck.config;

import com.ghostdeck.websocket.AgentWebSocketHandler;
import com.ghostdeck.websocket.ClientWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final AgentWebSocketHandler agentHandler;
    private final ClientWebSocketHandler clientHandler;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // PC Agent connects here using DeviceToken
        registry.addHandler(agentHandler, "/ws/agent")
                .setAllowedOrigins("*");

        // Browser client connects here using JWT
        registry.addHandler(clientHandler, "/ws/client")
                .setAllowedOrigins("*");
    }
}
