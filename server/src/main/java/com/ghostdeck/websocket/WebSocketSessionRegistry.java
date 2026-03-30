package com.ghostdeck.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory registry mapping deviceId → agent WS session and sessionId → client WS session.
 * Single-server (v1). v2 will replace cross-server lookup with Redis Pub/Sub.
 */
@Component
public class WebSocketSessionRegistry {

    // deviceId → agent session
    private final ConcurrentHashMap<Long, WebSocketSession> agentSessions = new ConcurrentHashMap<>();
    // sessionId → client session
    private final ConcurrentHashMap<String, WebSocketSession> clientSessions = new ConcurrentHashMap<>();

    public void registerAgent(Long deviceId, WebSocketSession session) {
        agentSessions.put(deviceId, session);
    }

    public void removeAgent(Long deviceId) {
        agentSessions.remove(deviceId);
    }

    public Optional<WebSocketSession> getAgent(Long deviceId) {
        return Optional.ofNullable(agentSessions.get(deviceId));
    }

    public void registerClient(String sessionId, WebSocketSession session) {
        clientSessions.put(sessionId, session);
    }

    public void removeClient(String sessionId) {
        clientSessions.remove(sessionId);
    }

    public Optional<WebSocketSession> getClient(String sessionId) {
        return Optional.ofNullable(clientSessions.get(sessionId));
    }

    public int agentCount()  { return agentSessions.size(); }
    public int clientCount() { return clientSessions.size(); }
}
