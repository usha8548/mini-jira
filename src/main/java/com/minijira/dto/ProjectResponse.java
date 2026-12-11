package com.minijira.dto;

import java.time.Instant;

public record ProjectResponse(
        Long id,
        Long organizationId,
        String keyCode,
        String name,
        String description,
        Instant createdAt
) {
}
