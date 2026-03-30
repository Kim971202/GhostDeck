package com.ghostdeck.session;

public record SessionStatus(
        String sessionId,
        String status,
        String sessionType,
        long bytesTransferred
) {}
