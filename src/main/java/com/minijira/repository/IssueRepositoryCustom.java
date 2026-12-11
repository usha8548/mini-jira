package com.minijira.repository;

import com.minijira.domain.IssueEntity;
import com.minijira.domain.IssuePriority;
import com.minijira.domain.IssueStatus;
import java.util.List;

public interface IssueRepositoryCustom {

    List<IssueEntity> findIssuesByCursor(
            Long organizationId,
            Long projectId,
            IssueStatus status,
            IssuePriority priority,
            Long assigneeId,
            String searchQuery,
            Long cursorId,
            int fetchLimit);
}
