package com.minijira.dto;

import com.minijira.domain.OrganizationRole;
import java.time.Instant;

public record OrganizationSummaryResponse(
        Long id,
        String name,
        String slug,
        OrganizationRole role,
        Instant createdAt
) {
}
