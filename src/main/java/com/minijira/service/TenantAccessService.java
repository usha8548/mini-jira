package com.minijira.service;

import com.minijira.domain.OrganizationMemberEntity;
import com.minijira.domain.OrganizationRole;
import com.minijira.repository.OrganizationMemberRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enforces multi-tenant organization membership and role hierarchy checks.
 */
@Service
public class TenantAccessService {

    private final OrganizationMemberRepository memberRepository;

    public TenantAccessService(OrganizationMemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    @Transactional(readOnly = true)
    public OrganizationMemberEntity requireRole(Long orgId, Long userId, OrganizationRole minimumRole) {
        OrganizationMemberEntity membership = memberRepository.findByOrganizationIdAndUserId(orgId, userId)
                .orElseThrow(() -> new AccessDeniedException(
                        "User is not a member of organization " + orgId));

        if (!membership.getRole().hasAtLeast(minimumRole)) {
            throw new AccessDeniedException(
                    "Role " + membership.getRole() + " lacks required privilege " + minimumRole);
        }
        return membership;
    }

    @Transactional(readOnly = true)
    public void verifyOrganizationMember(Long orgId, Long userId) {
        if (!memberRepository.existsByOrganizationIdAndUserId(orgId, userId)) {
            throw new IllegalArgumentException("User " + userId + " is not a member of organization " + orgId);
        }
    }
}
