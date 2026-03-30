package com.ghostdeck.device;

import com.ghostdeck.user.User;
import com.ghostdeck.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no ambiguous chars

    private final DeviceRepository deviceRepository;
    private final UserRepository userRepository;
    private final RedisTemplate<String, String> redisTemplate;

    /** Issue a 6-char registration code (5-min TTL) for the authenticated user. */
    public String issueRegistrationCode(Long userId) {
        String code = generateCode(6);
        redisTemplate.opsForValue().set("register:code:" + code, String.valueOf(userId), Duration.ofMinutes(5));
        return code;
    }

    /** Called by the PC Agent: validate code, create Device, return DeviceToken. */
    @Transactional
    public DeviceRegistrationResponse register(DeviceRegistrationRequest request) {
        String key = "register:code:" + request.code();
        String userIdStr = redisTemplate.opsForValue().get(key);
        if (userIdStr == null) {
            throw new IllegalArgumentException("Invalid or expired registration code");
        }

        Long userId = Long.valueOf(userIdStr);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("User not found"));

        String deviceToken = UUID.randomUUID().toString();

        Device device = Device.builder()
                .user(user)
                .deviceName(request.deviceName())
                .osInfo(request.osInfo())
                .deviceToken(deviceToken)
                .build();
        deviceRepository.save(device);

        redisTemplate.delete(key); // one-time use

        return new DeviceRegistrationResponse(device.getId(), deviceToken);
    }

    public List<DeviceInfo> listDevices(Long userId) {
        return deviceRepository.findByUserId(userId).stream()
                .map(d -> {
                    boolean online = Boolean.TRUE.equals(
                            redisTemplate.hasKey("device:online:" + d.getId()));
                    return new DeviceInfo(d.getId(), d.getDeviceName(), d.getOsInfo(),
                            online, d.getLastSeen());
                })
                .toList();
    }

    @Transactional
    public void deleteDevice(Long deviceId, Long userId) {
        Device device = deviceRepository.findByIdAndUserId(deviceId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Device not found"));
        redisTemplate.delete("device:online:" + deviceId);
        deviceRepository.delete(device);
    }

    private String generateCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(CHARS.charAt(RANDOM.nextInt(CHARS.length())));
        }
        return sb.toString();
    }
}
