package com.ghostdeck.session;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * Redis-backed session state store.
 *
 * Key: session:{sessionId}  Type: Hash  TTL: deleted on session end
 *
 * Fields:
 *   userId, deviceId, status (PENDING | ACTIVE | SUSPENDED | CLOSED),
 *   sessionType (RELAY | P2P | TURN), bytesTransferred
 */
@Component
@RequiredArgsConstructor
public class RedisSessionStore {

    private static final String PREFIX = "session:";

    private final RedisTemplate<String, String> redis;

    public void create(String sessionId, Long userId, Long deviceId) {
        String key = PREFIX + sessionId;
        redis.opsForHash().putAll(key, Map.of(
                "userId",           String.valueOf(userId),
                "deviceId",         String.valueOf(deviceId),
                "status",           "PENDING",
                "sessionType",      "RELAY",
                "bytesTransferred", "0"
        ));
    }

    public Optional<Map<Object, Object>> get(String sessionId) {
        Map<Object, Object> data = redis.opsForHash().entries(PREFIX + sessionId);
        return data.isEmpty() ? Optional.empty() : Optional.of(data);
    }

    public void updateStatus(String sessionId, String status) {
        redis.opsForHash().put(PREFIX + sessionId, "status", status);
    }

    public void incrementBytes(String sessionId, long bytes) {
        redis.opsForHash().increment(PREFIX + sessionId, "bytesTransferred", bytes);
    }

    public void delete(String sessionId) {
        redis.delete(PREFIX + sessionId);
    }

    public boolean exists(String sessionId) {
        return Boolean.TRUE.equals(redis.hasKey(PREFIX + sessionId));
    }
}
