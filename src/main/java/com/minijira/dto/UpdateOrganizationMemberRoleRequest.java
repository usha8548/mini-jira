package com.minijira.dto;

import com.minijira.domain.OrganizationRole;
import jakarta.validation.constraints.NotNull;

public record UpdateOrganizationMemberRoleRequest(@NotNull OrganizationRole role) {
}
