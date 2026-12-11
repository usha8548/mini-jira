package com.minijira.dto;

import java.time.Instant;

public record IssueActivityLogResponse(
        Long id,
        Long issueId,
        Long actorId,
        String actionType,
        String oldValue,
        String newValue,
        Instant createdAt
) {
}
