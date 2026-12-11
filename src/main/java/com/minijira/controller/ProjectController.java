package com.minijira.controller;

import com.minijira.dto.CreateProjectRequest;
import com.minijira.dto.ProjectResponse;
import com.minijira.dto.UpdateProjectRequest;
import com.minijira.security.AuthenticatedUser;
import com.minijira.service.ProjectService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orgs/{orgId}/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public ResponseEntity<List<ProjectResponse>> listProjects(
            @PathVariable Long orgId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(projectService.listProjects(orgId, currentUser.userId()));
    }

    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> getProject(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(projectService.getProject(orgId, projectId, currentUser.userId()));
    }

    @PostMapping
    public ResponseEntity<ProjectResponse> createProject(
            @PathVariable Long orgId,
            @Valid @RequestBody CreateProjectRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.createProject(orgId, currentUser.userId(), request));
    }

    @PatchMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> updateProject(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @Valid @RequestBody UpdateProjectRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(projectService.updateProject(orgId, projectId, currentUser.userId(), request));
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> deleteProject(
            @PathVariable Long orgId,
            @PathVariable Long projectId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        projectService.deleteProject(orgId, projectId, currentUser.userId());
        return ResponseEntity.noContent().build();
    }
}
