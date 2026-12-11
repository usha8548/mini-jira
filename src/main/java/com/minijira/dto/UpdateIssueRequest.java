package com.minijira.dto;

import com.minijira.domain.IssuePriority;
import com.minijira.domain.IssueStatus;
import jakarta.validation.constraints.Size;

public record UpdateIssueRequest(
        @Size(max = 200, message = "title must not exceed 200 characters")
        String title,

        String description,

        IssueStatus status,

        IssuePriority priority,

        Long assigneeId,

        Boolean unassign,

        Long version
) {
}
