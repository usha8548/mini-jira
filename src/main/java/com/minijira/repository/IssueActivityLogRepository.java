package com.minijira.repository;

import com.minijira.domain.IssueActivityLogEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IssueActivityLogRepository extends JpaRepository<IssueActivityLogEntity, Long> {
    List<IssueActivityLogEntity> findAllByIssueIdOrderByCreatedAtDescIdDesc(Long issueId);
}
