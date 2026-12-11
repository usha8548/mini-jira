package com.minijira.repository;

import com.minijira.domain.IssueEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IssueRepository extends JpaRepository<IssueEntity, Long>, IssueRepositoryCustom {

    Optional<IssueEntity> findByIdAndOrganizationIdAndProjectId(Long id, Long organizationId, Long projectId);

    @Query("SELECT COALESCE(MAX(i.issueNumber), 0) FROM IssueEntity i WHERE i.projectId = :projectId")
    int findMaxIssueNumberByProjectId(@Param("projectId") Long projectId);
}
