package com.ghostdeck.session;

import com.ghostdeck.device.Device;
import com.ghostdeck.device.DeviceRepository;
import com.ghostdeck.monitoring.MetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SessionService {

    private final DeviceRepository deviceRepository;
    private final RedisSessionStore sessionStore;
    private final SessionLogRepository sessionLogRepository;
    private final RedisTemplate<String, String> redis;
    private final MetricsService metricsService;

    @Transactional
    public SessionCreateResponse create(Long userId, Long deviceId) {
        Device device = deviceRepository.findByIdAndUserId(deviceId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Device not found"));

        if (!Boolean.TRUE.equals(redis.hasKey("device:online:" + deviceId))) {
            throw new IllegalStateException("Device is offline");
        }

        String sessionId = UUID.randomUUID().toString();
        sessionStore.create(sessionId, userId, deviceId);

        SessionLog log = SessionLog.builder()
                .userId(userId)
                .deviceId(deviceId)
                .sessionType(SessionLog.SessionType.RELAY)
                .startedAt(LocalDateTime.now())
                .build();
        sessionLogRepository.save(log);

        metricsService.sessionCreated();
        return new SessionCreateResponse(sessionId, device.getDeviceName());
    }

    public SessionStatus getStatus(String sessionId, Long userId) {
        Map<Object, Object> data = sessionStore.get(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!String.valueOf(userId).equals(data.get("userId"))) {
            throw new SecurityException("Access denied");
        }
        return new SessionStatus(
                sessionId,
                (String) data.get("status"),
                (String) data.get("sessionType"),
                Long.parseLong((String) data.get("bytesTransferred"))
        );
    }

    @Transactional
    public void terminate(String sessionId, Long userId) {
        Map<Object, Object> data = sessionStore.get(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!String.valueOf(userId).equals(data.get("userId"))) {
            throw new SecurityException("Access denied");
        }
        sessionStore.updateStatus(sessionId, "CLOSED");
        sessionStore.delete(sessionId);
        metricsService.sessionClosed();
    }
}
