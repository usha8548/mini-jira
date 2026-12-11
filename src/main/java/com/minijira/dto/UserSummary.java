package com.minijira.dto;

public record UserSummary(
        Long id,
        String email,
        String fullName
) {
}
