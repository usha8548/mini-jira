package com.minijira.dto;

import com.minijira.domain.OrganizationRole;
import java.time.Instant;

public record OrganizationInvitationResponse(String email, OrganizationRole role, String token, Instant expiresAt) { }
