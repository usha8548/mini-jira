package com.minijira.service;

import com.minijira.domain.OrganizationEntity;
import com.minijira.domain.OrganizationRole;
import com.minijira.domain.ProjectEntity;
import com.minijira.dto.CreateProjectRequest;
import com.minijira.dto.ProjectResponse;
import com.minijira.dto.UpdateProjectRequest;
import com.minijira.exception.ConflictException;
import com.minijira.exception.ResourceNotFoundException;
import com.minijira.repository.OrganizationRepository;
import com.minijira.repository.ProjectRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

    private final TenantAccessService tenantAccessService;
    private final OrganizationRepository organizationRepository;
    private final ProjectRepository projectRepository;

    public ProjectService(
            TenantAccessService tenantAccessService,
            OrganizationRepository organizationRepository,
            ProjectRepository projectRepository) {
        this.tenantAccessService = tenantAccessService;
        this.organizationRepository = organizationRepository;
        this.projectRepository = projectRepository;
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects(Long orgId, Long userId) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.VIEWER);
        return projectRepository.findAllByOrganizationIdOrderByIdAsc(orgId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(Long orgId, Long projectId, Long userId) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.VIEWER);
        ProjectEntity project = projectRepository.findByIdAndOrganizationId(projectId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        return toResponse(project);
    }

    @Transactional
    public ProjectResponse createProject(Long orgId, Long userId, CreateProjectRequest request) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.ADMIN);

        String normalizedKey = request.keyCode().trim().toUpperCase(Locale.ROOT);
        if (projectRepository.existsByOrganizationIdAndKeyCodeIgnoreCase(orgId, normalizedKey)) {
            throw new ConflictException("Project key already exists in organization: " + normalizedKey);
        }

        OrganizationEntity org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + orgId));

        ProjectEntity project = new ProjectEntity();
        project.setOrganization(org);
        project.setKeyCode(normalizedKey);
        project.setName(request.name().trim());
        project.setDescription(request.description());

        return toResponse(projectRepository.save(project));
    }

    @Transactional
    public ProjectResponse updateProject(Long orgId, Long projectId, Long userId, UpdateProjectRequest request) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.ADMIN);

        ProjectEntity project = projectRepository.findByIdAndOrganizationId(projectId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));

        if (request.name() != null && !request.name().isBlank()) {
            project.setName(request.name().trim());
        }
        if (request.description() != null) {
            project.setDescription(request.description());
        }

        return toResponse(projectRepository.save(project));
    }

    @Transactional
    public void deleteProject(Long orgId, Long projectId, Long userId) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.ADMIN);

        ProjectEntity project = projectRepository.findByIdAndOrganizationId(projectId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        projectRepository.delete(project);
    }

    private ProjectResponse toResponse(ProjectEntity project) {
        return new ProjectResponse(
                project.getId(),
                project.getOrganization().getId(),
                project.getKeyCode(),
                project.getName(),
                project.getDescription(),
                project.getCreatedAt()
        );
    }
}
