package com.minijira.dto;

import com.minijira.domain.IssuePriority;
import com.minijira.domain.IssueStatus;
import java.time.Instant;

public record IssueResponse(
        Long id,
        Long organizationId,
        Long projectId,
        Integer issueNumber,
        String title,
        String description,
        IssueStatus status,
        IssuePriority priority,
        Long reporterId,
        Long assigneeId,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
