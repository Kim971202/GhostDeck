package com.ghostdeck.auth;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        Long userId,
        String email,
        String name
) {}
