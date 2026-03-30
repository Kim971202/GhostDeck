package com.ghostdeck.device;

public record DeviceRegistrationRequest(
        String code,
        String deviceName,
        String osInfo
) {}
