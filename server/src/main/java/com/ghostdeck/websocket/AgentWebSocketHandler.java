package com.ghostdeck.websocket;

import com.ghostdeck.device.Device;
import com.ghostdeck.device.DeviceRepository;
import com.ghostdeck.monitoring.MetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.time.Duration;
import java.util.Optional;

/**
 * Handles WebSocket connections from PC Agents.
 *
 * Auth: ?token=<deviceToken> query parameter.
 * On connect: marks device online in Redis (30s TTL, refreshed by heartbeat).
 * Binary messages: screen frames → relay to paired client session.
 * Text messages: AGENT_READY, HEARTBEAT → update state / refresh TTL.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentWebSocketHandler extends AbstractWebSocketHandler {

    private static final String ATTR_DEVICE_ID = "deviceId";
    private static final String ATTR_SESSION_ID = "sessionId";

    private final DeviceRepository deviceRepository;
    private final WebSocketSessionRegistry registry;
    private final RelayService relayService;
    private final RedisTemplate<String, String> redis;
    private final MetricsService metrics;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = extractToken(session);
        Optional<Device> deviceOpt = deviceRepository.findByDeviceToken(token);
        if (deviceOpt.isEmpty()) {
            log.warn("Agent WS rejected — unknown token");
            session.close(CloseStatus.NOT_ACCEPTABLE);
            return;
        }

        Device device = deviceOpt.get();
        session.getAttributes().put(ATTR_DEVICE_ID, device.getId());
        registry.registerAgent(device.getId(), session);
        markOnline(device.getId());
        metrics.agentConnected();
        log.info("Agent connected: deviceId={}, name={}", device.getId(), device.getDeviceName());
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        Long deviceId = (Long) session.getAttributes().get(ATTR_DEVICE_ID);
        String sessionId = (String) session.getAttributes().get(ATTR_SESSION_ID);
        if (sessionId != null) {
            relayService.relayFrame(sessionId, deviceId, message);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Long deviceId = (Long) session.getAttributes().get(ATTR_DEVICE_ID);
        String payload = message.getPayload();
        log.debug("Agent text (deviceId={}): {}", deviceId, payload);

        if (payload.contains("\"HEARTBEAT\"")) {
            markOnline(deviceId);
        } else if (payload.contains("\"SESSION_LINKED\"")) {
            // Agent acknowledges session link; sessionId already stored on session start
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long deviceId = (Long) session.getAttributes().get(ATTR_DEVICE_ID);
        if (deviceId != null) {
            registry.removeAgent(deviceId);
            redis.delete("device:online:" + deviceId);
            metrics.agentDisconnected();
            log.info("Agent disconnected: deviceId={}, status={}", deviceId, status);
        }
    }

    public void linkSession(Long deviceId, String sessionId) {
        registry.getAgent(deviceId).ifPresent(session ->
                session.getAttributes().put(ATTR_SESSION_ID, sessionId));
    }

    private void markOnline(Long deviceId) {
        redis.opsForValue().set("device:online:" + deviceId, "1", Duration.ofSeconds(30));
    }

    private String extractToken(WebSocketSession session) {
        String query = session.getUri() != null ? session.getUri().getQuery() : "";
        if (query == null) return "";
        for (String param : query.split("&")) {
            if (param.startsWith("token=")) return param.substring(6);
        }
        return "";
    }
}
