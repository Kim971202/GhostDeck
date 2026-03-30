package com.ghostdeck.session;

public record SessionCreateResponse(
        String sessionId,
        String deviceName
) {}
