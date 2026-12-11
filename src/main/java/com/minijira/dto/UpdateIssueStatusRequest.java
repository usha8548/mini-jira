package com.minijira.dto;

import com.minijira.domain.IssueStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateIssueStatusRequest(
        @NotNull(message = "status is required")
        IssueStatus status,

        Long version
) {
}
