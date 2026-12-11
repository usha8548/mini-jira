package com.minijira.controller;

import com.minijira.dto.AcceptOrganizationInvitationRequest;
import com.minijira.dto.OrganizationMemberResponse;
import com.minijira.security.AuthenticatedUser;
import com.minijira.service.OrganizationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/org-invitations")
public class OrganizationInvitationController {
    private final OrganizationService organizationService;

    public OrganizationInvitationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @PostMapping("/accept")
    public ResponseEntity<OrganizationMemberResponse> acceptInvitation(
            @Valid @RequestBody AcceptOrganizationInvitationRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(organizationService.acceptInvitation(currentUser.userId(), request));
    }
}
