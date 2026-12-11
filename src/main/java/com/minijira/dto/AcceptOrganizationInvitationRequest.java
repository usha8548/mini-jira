package com.minijira.dto;

import jakarta.validation.constraints.NotBlank;

public record AcceptOrganizationInvitationRequest(@NotBlank String token) { }
