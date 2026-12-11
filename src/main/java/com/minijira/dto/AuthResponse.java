package com.minijira.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        UserSummary user
) {
}
