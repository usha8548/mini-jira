package com.minijira.dto;

import com.minijira.domain.OrganizationRole;
import java.time.Instant;

public record OrganizationMemberResponse(
        Long userId,
        String email,
        String fullName,
        OrganizationRole role,
        Instant joinedAt
) {
}
