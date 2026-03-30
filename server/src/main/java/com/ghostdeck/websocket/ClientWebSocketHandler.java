package com.ghostdeck.websocket;

import com.ghostdeck.auth.JwtTokenProvider;
import com.ghostdeck.monitoring.MetricsService;
import com.ghostdeck.session.RedisSessionStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.util.Map;
import java.util.Optional;

/**
 * Handles WebSocket connections from Browser clients.
 *
 * Auth: ?token=<JWT> query parameter.
 * On connect: validates JWT, looks up sessionId, registers in registry.
 * Text messages: mouse/keyboard/clipboard input → relay to paired agent.
 * Binary messages: not expected from client (ignored).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClientWebSocketHandler extends AbstractWebSocketHandler {

    private static final String ATTR_USER_ID    = "userId";
    private static final String ATTR_SESSION_ID = "sessionId";
    private static final String ATTR_DEVICE_ID  = "deviceId";

    private final JwtTokenProvider jwtTokenProvider;
    private final WebSocketSessionRegistry registry;
    private final RedisSessionStore sessionStore;
    private final RelayService relayService;
    private final MetricsService metrics;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = extractParam(session, "token");
        String sessionId = extractParam(session, "sessionId");

        if (!jwtTokenProvider.validateAccessToken(token)) {
            log.warn("Client WS rejected — invalid JWT");
            session.close(CloseStatus.NOT_ACCEPTABLE);
            return;
        }

        Long userId = jwtTokenProvider.getUserIdFromToken(token);

        Optional<Map<Object, Object>> data = sessionStore.get(sessionId);
        if (data.isEmpty()) {
            log.warn("Client WS rejected — session not found: {}", sessionId);
            session.close(CloseStatus.NOT_ACCEPTABLE);
            return;
        }

        Map<Object, Object> sessionData = data.get();
        if (!String.valueOf(userId).equals(sessionData.get("userId"))) {
            log.warn("Client WS rejected — session ownership mismatch");
            session.close(CloseStatus.NOT_ACCEPTABLE);
            return;
        }

        Long deviceId = Long.valueOf((String) sessionData.get("deviceId"));
        session.getAttributes().put(ATTR_USER_ID,    userId);
        session.getAttributes().put(ATTR_SESSION_ID, sessionId);
        session.getAttributes().put(ATTR_DEVICE_ID,  deviceId);

        registry.registerClient(sessionId, session);
        sessionStore.updateStatus(sessionId, "ACTIVE");
        metrics.clientConnected();
        log.info("Client connected: userId={}, sessionId={}", userId, sessionId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Long deviceId = (Long) session.getAttributes().get(ATTR_DEVICE_ID);
        if (deviceId != null) {
            relayService.relayInput(deviceId, message);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String sessionId = (String) session.getAttributes().get(ATTR_SESSION_ID);
        if (sessionId != null) {
            registry.removeClient(sessionId);
            sessionStore.updateStatus(sessionId, "SUSPENDED");
            metrics.clientDisconnected();
            log.info("Client disconnected: sessionId={}, status={}", sessionId, status);
        }
    }

    private String extractParam(WebSocketSession session, String name) {
        String query = session.getUri() != null ? session.getUri().getQuery() : "";
        if (query == null) return "";
        for (String param : query.split("&")) {
            if (param.startsWith(name + "=")) return param.substring(name.length() + 1);
        }
        return "";
    }
}
