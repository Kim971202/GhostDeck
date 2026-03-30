package com.ghostdeck.device;

import java.time.LocalDateTime;

public record DeviceInfo(
        Long id,
        String deviceName,
        String osInfo,
        boolean online,
        LocalDateTime lastSeen
) {}
