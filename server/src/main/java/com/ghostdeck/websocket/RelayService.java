package com.ghostdeck.websocket;

import com.ghostdeck.monitoring.MetricsService;
import com.ghostdeck.session.RedisSessionStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;

/**
 * Core relay: forwards frames and input events between agent and browser client.
 *
 * Binary (screen frames): Agent → Server → Client  (zero-parse, forward as-is)
 * Text  (input/control):  Client → Server → Agent
 *
 * Backpressure:
 *   - If client send-buffer > WARN threshold → send QUALITY_CHANGE to agent
 *   - If client send-buffer > DROP threshold → drop frame, keep latest only
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RelayService {

    @Value("${ghostdeck.websocket.send-buffer-warn-bytes:524288}")
    private int warnBytes;

    @Value("${ghostdeck.websocket.send-buffer-drop-bytes:2097152}")
    private int dropBytes;

    private final WebSocketSessionRegistry registry;
    private final RedisSessionStore sessionStore;
    private final MetricsService metrics;

    /** Relay binary screen frame: Agent → Client */
    public void relayFrame(String sessionId, Long deviceId, BinaryMessage frame) {
        registry.getClient(sessionId).ifPresentOrElse(client -> {
            try {
                int bufferSize = estimateBuffer(client);
                if (bufferSize > dropBytes) {
                    metrics.frameDrop();
                    log.debug("Dropping frame — client buffer full (session={})", sessionId);
                    return;
                }
                if (bufferSize > warnBytes) {
                    sendQualityHint(deviceId, 10, 50); // reduce to 10fps, q=50
                }

                long bytes = frame.getPayloadLength();
                synchronized (client) {
                    client.sendMessage(frame);
                }
                sessionStore.incrementBytes(sessionId, bytes);
                metrics.frameRelayed(bytes);

            } catch (IOException e) {
                log.warn("Failed to relay frame to client (session={}): {}", sessionId, e.getMessage());
            }
        }, () -> log.debug("No client for session {}, dropping frame", sessionId));
    }

    /** Relay text input/control message: Client → Agent */
    public void relayInput(Long deviceId, TextMessage message) {
        registry.getAgent(deviceId).ifPresentOrElse(agent -> {
            try {
                synchronized (agent) {
                    agent.sendMessage(message);
                }
            } catch (IOException e) {
                log.warn("Failed to relay input to agent (deviceId={}): {}", deviceId, e.getMessage());
            }
        }, () -> log.debug("No agent for deviceId {}", deviceId));
    }

    /** Send QUALITY_CHANGE control message to agent. */
    public void sendQualityHint(Long deviceId, int fps, int jpegQuality) {
        registry.getAgent(deviceId).ifPresent(agent -> {
            String msg = String.format(
                    "{\"type\":\"QUALITY_CHANGE\",\"fps\":%d,\"jpegQuality\":%d}", fps, jpegQuality);
            try {
                synchronized (agent) {
                    agent.sendMessage(new TextMessage(msg));
                }
            } catch (IOException e) {
                log.warn("Failed to send quality hint to agent {}: {}", deviceId, e.getMessage());
            }
        });
    }

    /**
     * Rough buffer estimate — Spring's WebSocketSession doesn't expose buffer size directly.
     * In a real implementation, use a custom send-buffer counter updated on send/flush.
     */
    private int estimateBuffer(WebSocketSession session) {
        // TODO: track pending bytes with AtomicLong per session for precise backpressure
        return 0;
    }
}
