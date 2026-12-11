package com.minijira.controller;

import com.minijira.domain.IssuePriority;
import com.minijira.domain.IssueStatus;
import com.minijira.dto.CreateIssueRequest;
import com.minijira.dto.IssueActivityLogResponse;
import com.minijira.dto.IssueCursorPageResponse;
import com.minijira.dto.IssueResponse;
import com.minijira.dto.UpdateIssueRequest;
import com.minijira.dto.UpdateIssueStatusRequest;
import com.minijira.security.AuthenticatedUser;
import com.minijira.service.IssueService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orgs/{orgId}/projects/{projectId}/issues")
public class IssueController {

    private final IssueService issueService;

    public IssueController(IssueService issueService) {
        this.issueService = issueService;
    }

    @GetMapping
    public ResponseEntity<IssueCursorPageResponse> listIssues(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @RequestParam(required = false) IssueStatus status,
            @RequestParam(required = false) IssuePriority priority,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(issueService.listIssues(
                orgId, projectId, currentUser.userId(), status, priority, assigneeId, q, cursor, limit));
    }

    @GetMapping("/{issueId}")
    public ResponseEntity<IssueResponse> getIssue(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(issueService.getIssue(orgId, projectId, issueId, currentUser.userId()));
    }

    @GetMapping("/{issueId}/activity")
    public ResponseEntity<List<IssueActivityLogResponse>> getActivityLogs(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(issueService.getActivityLogs(orgId, projectId, issueId, currentUser.userId()));
    }

    @PostMapping
    public ResponseEntity<IssueResponse> createIssue(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @Valid @RequestBody CreateIssueRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(issueService.createIssue(orgId, projectId, currentUser.userId(), request));
    }

    @PutMapping("/{issueId}")
    public ResponseEntity<IssueResponse> replaceIssue(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @Valid @RequestBody UpdateIssueRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(issueService.updateIssue(orgId, projectId, issueId, currentUser.userId(), request));
    }

    @PatchMapping("/{issueId}")
    public ResponseEntity<IssueResponse> updateIssue(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @Valid @RequestBody UpdateIssueRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(issueService.updateIssue(orgId, projectId, issueId, currentUser.userId(), request));
    }

    @PatchMapping("/{issueId}/status")
    public ResponseEntity<IssueResponse> transitionStatus(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @Valid @RequestBody UpdateIssueStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(
                issueService.transitionStatus(orgId, projectId, issueId, currentUser.userId(), request));
    }

    @DeleteMapping("/{issueId}")
    public ResponseEntity<Void> deleteIssue(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        issueService.deleteIssue(orgId, projectId, issueId, currentUser.userId());
        return ResponseEntity.noContent().build();
    }
}
