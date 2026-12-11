package com.minijira.security;

public record AuthenticatedUser(
        Long userId,
        String email,
        String fullName
) {
}
