package com.minijira.repository;

import com.minijira.domain.IssueEntity;
import com.minijira.domain.IssuePriority;
import com.minijira.domain.IssueStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class IssueRepositoryImpl implements IssueRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<IssueEntity> findIssuesByCursor(
            Long organizationId,
            Long projectId,
            IssueStatus status,
            IssuePriority priority,
            Long assigneeId,
            String searchQuery,
            Long cursorId,
            int fetchLimit) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<IssueEntity> cq = cb.createQuery(IssueEntity.class);
        Root<IssueEntity> root = cq.from(IssueEntity.class);
        root.fetch("reporter", JoinType.LEFT);
        root.fetch("assignee", JoinType.LEFT);

        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(root.get("organizationId"), organizationId));
        predicates.add(cb.equal(root.get("projectId"), projectId));

        if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
        }
        if (priority != null) {
            predicates.add(cb.equal(root.get("priority"), priority));
        }
        if (assigneeId != null) {
            predicates.add(cb.equal(root.get("assignee").get("id"), assigneeId));
        }
        if (searchQuery != null && !searchQuery.isBlank()) {
            String escaped = escapeLikePattern(searchQuery.trim().toLowerCase(Locale.ROOT));
            String pattern = "%" + escaped + "%";
            Predicate titleMatch = cb.like(cb.lower(root.get("title")), pattern, '\\');
            Predicate descMatch = cb.and(
                    cb.isNotNull(root.get("description")),
                    cb.like(cb.lower(root.get("description")), pattern, '\\'));
            predicates.add(cb.or(titleMatch, descMatch));
        }
        if (cursorId != null) {
            predicates.add(cb.lt(root.get("id"), cursorId));
        }

        cq.where(predicates.toArray(Predicate[]::new));
        cq.orderBy(cb.desc(root.get("id")));

        return entityManager.createQuery(cq)
                .setMaxResults(fetchLimit)
                .getResultList();
    }

    private String escapeLikePattern(String input) {
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
