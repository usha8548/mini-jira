package com.minijira.controller;

import com.minijira.dto.CreateOrganizationRequest;
import com.minijira.dto.CreateOrganizationInvitationRequest;
import com.minijira.dto.OrganizationInvitationResponse;
import com.minijira.dto.AddOrganizationMemberRequest;
import com.minijira.dto.UpdateOrganizationMemberRoleRequest;
import com.minijira.dto.OrganizationMemberResponse;
import com.minijira.dto.OrganizationSummaryResponse;
import com.minijira.security.AuthenticatedUser;
import com.minijira.service.OrganizationService;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orgs")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public ResponseEntity<List<OrganizationSummaryResponse>> listMyOrganizations(
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(organizationService.listUserOrganizations(currentUser.userId()));
    }

    @PostMapping
    public ResponseEntity<OrganizationSummaryResponse> createOrganization(
            @Valid @RequestBody CreateOrganizationRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        OrganizationSummaryResponse created = organizationService.createOrganization(currentUser.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{orgId}/members")
    public ResponseEntity<List<OrganizationMemberResponse>> listMembers(
            @PathVariable Long orgId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(organizationService.listMembers(orgId, currentUser.userId()));
    }

    @PostMapping("/{orgId}/invitations")
    public ResponseEntity<OrganizationInvitationResponse> createInvitation(
            @PathVariable Long orgId,
            @Valid @RequestBody CreateOrganizationInvitationRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizationService.createInvitation(orgId, currentUser.userId(), request));
    }

    @PostMapping("/{orgId}/members")
    public ResponseEntity<OrganizationMemberResponse> addMember(
            @PathVariable Long orgId,
            @Valid @RequestBody AddOrganizationMemberRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizationService.addMember(orgId, currentUser.userId(), request));
    }

    @PatchMapping("/{orgId}/members/{userId}")
    public ResponseEntity<OrganizationMemberResponse> updateMemberRole(
            @PathVariable Long orgId,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateOrganizationMemberRoleRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(organizationService.updateMemberRole(orgId, currentUser.userId(), userId, request));
    }

    @DeleteMapping("/{orgId}/members/{userId}")
    public ResponseEntity<Void> removeMember(
            @PathVariable Long orgId,
            @PathVariable Long userId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        organizationService.removeMember(orgId, currentUser.userId(), userId);
        return ResponseEntity.noContent().build();
    }
}
