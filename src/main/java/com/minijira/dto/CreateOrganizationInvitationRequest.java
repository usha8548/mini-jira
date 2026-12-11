package com.minijira.dto;

import com.minijira.domain.OrganizationRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateOrganizationInvitationRequest(
        @Email @jakarta.validation.constraints.NotBlank @Size(max = 255) String email,
        @NotNull OrganizationRole role
) { }
