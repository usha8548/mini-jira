package com.minijira.dto;

import com.minijira.domain.OrganizationRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AddOrganizationMemberRequest(
        @NotBlank @Email String email,
        @NotNull OrganizationRole role
) {
}
