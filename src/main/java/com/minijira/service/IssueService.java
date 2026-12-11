package com.minijira.service;

import com.minijira.domain.IssueActivityLogEntity;
import com.minijira.domain.IssueEntity;
import com.minijira.domain.IssuePriority;
import com.minijira.domain.IssueStatus;
import com.minijira.domain.OrganizationRole;
import com.minijira.domain.UserEntity;
import com.minijira.dto.CreateIssueRequest;
import com.minijira.dto.IssueActivityLogResponse;
import com.minijira.dto.IssueCursorPageResponse;
import com.minijira.dto.IssueResponse;
import com.minijira.dto.UpdateIssueRequest;
import com.minijira.dto.UpdateIssueStatusRequest;
import com.minijira.exception.ConflictException;
import com.minijira.exception.InvalidStatusTransitionException;
import com.minijira.exception.ResourceNotFoundException;
import com.minijira.repository.IssueActivityLogRepository;
import com.minijira.repository.IssueRepository;
import com.minijira.repository.ProjectRepository;
import com.minijira.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IssueService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private static final String CURSOR_PREFIX = "id:";

    private final TenantAccessService tenantAccessService;
    private final ProjectRepository projectRepository;
    private final IssueRepository issueRepository;
    private final IssueActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;

    public IssueService(
            TenantAccessService tenantAccessService,
            ProjectRepository projectRepository,
            IssueRepository issueRepository,
            IssueActivityLogRepository activityLogRepository,
            UserRepository userRepository) {
        this.tenantAccessService = tenantAccessService;
        this.projectRepository = projectRepository;
        this.issueRepository = issueRepository;
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public IssueCursorPageResponse listIssues(
            Long orgId,
            Long projectId,
            Long userId,
            IssueStatus status,
            IssuePriority priority,
            Long assigneeId,
            String query,
            String cursor,
            Integer limit) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.VIEWER);
        requireProjectInOrganization(orgId, projectId);

        if (limit != null && limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
        int effectiveLimit = limit == null ? DEFAULT_PAGE_SIZE : Math.min(limit, MAX_PAGE_SIZE);
        Long cursorId = decodeCursor(cursor);

        List<IssueEntity> rows = issueRepository.findIssuesByCursor(
                orgId, projectId, status, priority, assigneeId, query, cursorId, effectiveLimit + 1);

        boolean hasMore = rows.size() > effectiveLimit;
        List<IssueEntity> pageRows = hasMore ? rows.subList(0, effectiveLimit) : rows;
        String nextCursor = hasMore ? encodeCursor(pageRows.getLast().getId()) : null;

        List<IssueResponse> items = pageRows.stream().map(this::toResponse).toList();
        return new IssueCursorPageResponse(items, nextCursor, hasMore);
    }

    @Transactional(readOnly = true)
    public IssueResponse getIssue(Long orgId, Long projectId, Long issueId, Long userId) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.VIEWER);
        IssueEntity issue = requireIssue(orgId, projectId, issueId);
        return toResponse(issue);
    }

    @Transactional(readOnly = true)
    public List<IssueActivityLogResponse> getActivityLogs(Long orgId, Long projectId, Long issueId, Long userId) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.VIEWER);
        requireIssue(orgId, projectId, issueId);
        return activityLogRepository.findAllByIssueIdOrderByCreatedAtDescIdDesc(issueId).stream()
                .map(this::toActivityResponse)
                .toList();
    }

    @Transactional
    public IssueResponse createIssue(Long orgId, Long projectId, Long userId, CreateIssueRequest request) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.MEMBER);
        requireProjectInOrganization(orgId, projectId);

        UserEntity reporter = loadUser(userId);
        UserEntity assignee = resolveAssignee(orgId, request.assigneeId());

        IssueStatus initialStatus = request.status() != null ? request.status() : IssueStatus.BACKLOG;
        if (!IssueStatus.BACKLOG.canTransitionTo(initialStatus)) {
            throw new InvalidStatusTransitionException(
                    "New issues must start in BACKLOG or TODO, not " + initialStatus);
        }

        int nextNumber = issueRepository.findMaxIssueNumberByProjectId(projectId) + 1;

        IssueEntity issue = new IssueEntity();
        issue.setOrganizationId(orgId);
        issue.setProjectId(projectId);
        issue.setIssueNumber(nextNumber);
        issue.setTitle(request.title().trim());
        issue.setDescription(request.description());
        issue.setStatus(initialStatus);
        issue.setPriority(request.priority() != null ? request.priority() : IssuePriority.MEDIUM);
        issue.setReporter(reporter);
        issue.setAssignee(assignee);

        IssueEntity saved = issueRepository.save(issue);
        activityLogRepository.save(buildLog(saved, reporter, "ISSUE_CREATED", null, saved.getStatus().name()));
        return toResponse(saved);
    }

    @Transactional
    public IssueResponse updateIssue(
            Long orgId, Long projectId, Long issueId, Long userId, UpdateIssueRequest request) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.MEMBER);
        IssueEntity issue = requireIssue(orgId, projectId, issueId);

        if (request.version() != null && !request.version().equals(issue.getVersion())) {
            throw new ConflictException("Issue version mismatch; expected " + issue.getVersion());
        }

        UserEntity actor = loadUser(userId);
        List<IssueActivityLogEntity> logs = new ArrayList<>();

        if (request.title() != null) {
            String trimmedTitle = request.title().trim();
            if (trimmedTitle.isEmpty()) {
                throw new IllegalArgumentException("title must not be blank");
            }
            String oldTitle = issue.getTitle();
            if (!oldTitle.equals(trimmedTitle)) {
                issue.setTitle(trimmedTitle);
                logs.add(buildLog(issue, actor, "TITLE_CHANGED", oldTitle, trimmedTitle));
            }
        }
        if (request.description() != null && !request.description().equals(issue.getDescription())) {
            String oldDescription = issue.getDescription();
            issue.setDescription(request.description());
            logs.add(buildLog(issue, actor, "DESCRIPTION_CHANGED", oldDescription, request.description()));
        }
        if (request.priority() != null && request.priority() != issue.getPriority()) {
            IssuePriority oldPriority = issue.getPriority();
            issue.setPriority(request.priority());
            logs.add(buildLog(issue, actor, "PRIORITY_CHANGED", oldPriority.name(), request.priority().name()));
        }

        if (request.status() != null && request.status() != issue.getStatus()) {
            IssueStatus currentStatus = issue.getStatus();
            IssueStatus targetStatus = request.status();
            if (!currentStatus.canTransitionTo(targetStatus)) {
                throw new InvalidStatusTransitionException(
                        "Invalid status transition from " + currentStatus + " to " + targetStatus);
            }
            issue.setStatus(targetStatus);
            logs.add(buildLog(issue, actor, "STATUS_CHANGED", currentStatus.name(), targetStatus.name()));
        }

        applyAssigneeChange(orgId, issue, actor, request, logs);

        IssueEntity saved = issueRepository.saveAndFlush(issue);
        if (!logs.isEmpty()) {
            activityLogRepository.saveAll(logs);
        }
        return toResponse(saved);
    }

    @Transactional
    public IssueResponse transitionStatus(
            Long orgId, Long projectId, Long issueId, Long userId, UpdateIssueStatusRequest request) {
        UpdateIssueRequest delegate = new UpdateIssueRequest(
                null, null, request.status(), null, null, null, request.version());
        return updateIssue(orgId, projectId, issueId, userId, delegate);
    }

    @Transactional
    public void deleteIssue(Long orgId, Long projectId, Long issueId, Long userId) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.ADMIN);
        IssueEntity issue = requireIssue(orgId, projectId, issueId);
        issueRepository.delete(issue);
    }

    private String encodeCursor(Long id) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((CURSOR_PREFIX + id).getBytes(StandardCharsets.UTF_8));
    }

    private Long decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(cursor.trim());
            String value = new String(decoded, StandardCharsets.UTF_8);
            if (!value.startsWith(CURSOR_PREFIX)) {
                throw new IllegalArgumentException("Invalid pagination cursor");
            }
            return Long.valueOf(value.substring(CURSOR_PREFIX.length()));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid pagination cursor");
        }
    }

    private void applyAssigneeChange(
            Long orgId,
            IssueEntity issue,
            UserEntity actor,
            UpdateIssueRequest request,
            List<IssueActivityLogEntity> logs) {
        Long oldAssigneeId = issue.getAssignee() != null ? issue.getAssignee().getId() : null;

        if (Boolean.TRUE.equals(request.unassign())) {
            if (oldAssigneeId != null) {
                issue.setAssignee(null);
                logs.add(buildLog(issue, actor, "ASSIGNEE_CHANGED", oldAssigneeId.toString(), null));
            }
            return;
        }

        if (request.assigneeId() != null && !request.assigneeId().equals(oldAssigneeId)) {
            UserEntity newAssignee = resolveAssignee(orgId, request.assigneeId());
            issue.setAssignee(newAssignee);
            logs.add(buildLog(
                    issue,
                    actor,
                    "ASSIGNEE_CHANGED",
                    oldAssigneeId != null ? oldAssigneeId.toString() : null,
                    newAssignee.getId().toString()));
        }
    }

    private void requireProjectInOrganization(Long orgId, Long projectId) {
        projectRepository.findByIdAndOrganizationId(projectId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    private IssueEntity requireIssue(Long orgId, Long projectId, Long issueId) {
        return issueRepository.findByIdAndOrganizationIdAndProjectId(issueId, orgId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Issue not found: " + issueId));
    }

    private UserEntity loadUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private UserEntity resolveAssignee(Long orgId, Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        tenantAccessService.verifyOrganizationMember(orgId, assigneeId);
        return loadUser(assigneeId);
    }

    private IssueActivityLogEntity buildLog(
            IssueEntity issue, UserEntity actor, String actionType, String oldValue, String newValue) {
        IssueActivityLogEntity log = new IssueActivityLogEntity();
        log.setIssue(issue);
        log.setActor(actor);
        log.setActionType(actionType);
        log.setOldValue(oldValue);
        log.setNewValue(newValue);
        return log;
    }

    private IssueResponse toResponse(IssueEntity issue) {
        return new IssueResponse(
                issue.getId(),
                issue.getOrganizationId(),
                issue.getProjectId(),
                issue.getIssueNumber(),
                issue.getTitle(),
                issue.getDescription(),
                issue.getStatus(),
                issue.getPriority(),
                issue.getReporter().getId(),
                issue.getAssignee() != null ? issue.getAssignee().getId() : null,
                issue.getVersion(),
                issue.getCreatedAt(),
                issue.getUpdatedAt()
        );
    }

    private IssueActivityLogResponse toActivityResponse(IssueActivityLogEntity log) {
        return new IssueActivityLogResponse(
                log.getId(),
                log.getIssue().getId(),
                log.getActor() != null ? log.getActor().getId() : null,
                log.getActionType(),
                log.getOldValue(),
                log.getNewValue(),
                log.getCreatedAt()
        );
    }
}
