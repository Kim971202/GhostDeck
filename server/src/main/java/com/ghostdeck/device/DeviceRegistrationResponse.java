package com.ghostdeck.device;

public record DeviceRegistrationResponse(
        Long deviceId,
        String deviceToken
) {}
