package com.minijira.service;

import com.minijira.domain.OrganizationEntity;
import com.minijira.domain.OrganizationMemberEntity;
import com.minijira.domain.OrganizationRole;
import com.minijira.dto.CreateOrganizationRequest;
import com.minijira.dto.CreateOrganizationInvitationRequest;
import com.minijira.dto.OrganizationInvitationResponse;
import com.minijira.dto.AcceptOrganizationInvitationRequest;
import com.minijira.dto.AddOrganizationMemberRequest;
import com.minijira.dto.UpdateOrganizationMemberRoleRequest;
import com.minijira.exception.ConflictException;
import com.minijira.dto.OrganizationMemberResponse;
import com.minijira.dto.OrganizationSummaryResponse;
import com.minijira.repository.OrganizationMemberRepository;
import com.minijira.repository.OrganizationInvitationRepository;
import com.minijira.domain.OrganizationInvitationEntity;
import com.minijira.repository.OrganizationRepository;
import com.minijira.repository.UserRepository;
import com.minijira.exception.ResourceNotFoundException;
import java.util.Locale;
import java.time.Instant;
import java.time.Duration;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.nio.charset.StandardCharsets;
import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationService {

    private final TenantAccessService tenantAccessService;
    private final OrganizationMemberRepository memberRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final OrganizationInvitationRepository invitationRepository;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public OrganizationService(
            TenantAccessService tenantAccessService,
            OrganizationMemberRepository memberRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            OrganizationInvitationRepository invitationRepository) {
        this.tenantAccessService = tenantAccessService;
        this.memberRepository = memberRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.invitationRepository = invitationRepository;
    }


    @Transactional
    public OrganizationSummaryResponse createOrganization(Long userId, CreateOrganizationRequest request) {
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));

        String name = request.name().trim();
        String baseSlug = toSlug(name);
        String slug = baseSlug;
        int suffix = 2;
        while (organizationRepository.findBySlug(slug).isPresent()) {
            String suffixText = "-" + suffix++;
            slug = baseSlug.substring(0, Math.min(baseSlug.length(), 120 - suffixText.length())) + suffixText;
        }

        OrganizationEntity organization = new OrganizationEntity();
        organization.setName(name);
        organization.setSlug(slug);
        organization = organizationRepository.save(organization);

        OrganizationMemberEntity membership = new OrganizationMemberEntity();
        membership.setOrganization(organization);
        membership.setUser(user);
        membership.setRole(OrganizationRole.OWNER);
        memberRepository.save(membership);

        return new OrganizationSummaryResponse(
                organization.getId(), organization.getName(), organization.getSlug(),
                membership.getRole(), organization.getCreatedAt());
    }

    private String toSlug(String value) {
        String slug = value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (slug.isBlank()) {
            slug = "organization";
        }
        return slug.substring(0, Math.min(slug.length(), 120));
    }


    @Transactional
    public OrganizationInvitationResponse createInvitation(
            Long orgId, Long actorId, CreateOrganizationInvitationRequest request) {
        tenantAccessService.requireRole(orgId, actorId, OrganizationRole.OWNER);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (request.role() == OrganizationRole.OWNER) {
            throw new IllegalArgumentException("OWNER invitations are not supported");
        }
        var existingUser = userRepository.findByEmailIgnoreCase(email);
        if (existingUser.isPresent()
                && memberRepository.existsByOrganizationIdAndUserId(orgId, existingUser.get().getId())) {
            throw new ConflictException("This user is already a member of the organization");
        }
        // Reissuing an invitation invalidates any older outstanding links for this email.
        var previousInvitations = invitationRepository
                .findAllByOrganizationIdAndEmailIgnoreCaseAndAcceptedAtIsNull(orgId, email);
        if (!previousInvitations.isEmpty()) {
            invitationRepository.deleteAll(previousInvitations);
        }

        byte[] random = new byte[32];
        SECURE_RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        OrganizationInvitationEntity invitation = new OrganizationInvitationEntity();
        invitation.setOrganization(organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + orgId)));
        invitation.setEmail(email);
        invitation.setRole(request.role());
        invitation.setTokenHash(hashToken(token));
        invitation.setInvitedBy(userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("Inviting user not found")));
        invitation.setExpiresAt(Instant.now().plus(Duration.ofDays(7)));
        invitationRepository.save(invitation);
        return new OrganizationInvitationResponse(email, request.role(), token, invitation.getExpiresAt());
    }

    @Transactional
    public OrganizationMemberResponse acceptInvitation(Long userId, AcceptOrganizationInvitationRequest request) {
        OrganizationInvitationEntity invitation = invitationRepository
                .findPendingByTokenHashForUpdate(hashToken(request.token()))
                .orElseThrow(() -> new ResourceNotFoundException("Invitation is invalid or has already been used"));
        if (invitation.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalArgumentException("Invitation has expired");
        }
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
        if (!user.getEmail().equalsIgnoreCase(invitation.getEmail())) {
            throw new AccessDeniedException("This invitation was issued for a different email address");
        }
        if (memberRepository.existsByOrganizationIdAndUserId(invitation.getOrganization().getId(), userId)) {
            throw new ConflictException("You are already a member of this organization");
        }
        OrganizationMemberEntity membership = new OrganizationMemberEntity();
        membership.setOrganization(invitation.getOrganization());
        membership.setUser(user);
        membership.setRole(invitation.getRole());
        membership = memberRepository.save(membership);
        Instant acceptedAt = Instant.now();
        var outstandingInvitations = invitationRepository.findAllByOrganizationIdAndEmailIgnoreCaseAndAcceptedAtIsNull(
                invitation.getOrganization().getId(), invitation.getEmail());
        outstandingInvitations.forEach(pending -> pending.setAcceptedAt(acceptedAt));
        invitationRepository.saveAll(outstandingInvitations);
        return toMemberResponse(membership);
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    @Transactional
    public OrganizationMemberResponse addMember(Long orgId, Long actorId, AddOrganizationMemberRequest request) {
        tenantAccessService.requireRole(orgId, actorId, OrganizationRole.OWNER);
        var user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No registered user found for email: " + request.email().trim()));
        if (memberRepository.existsByOrganizationIdAndUserId(orgId, user.getId())) {
            throw new ConflictException("User is already a member of this organization");
        }
        if (request.role() == OrganizationRole.OWNER) {
            throw new IllegalArgumentException("Use role management to transfer ownership; OWNER cannot be assigned here");
        }
        var organization = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + orgId));
        OrganizationMemberEntity membership = new OrganizationMemberEntity();
        membership.setOrganization(organization);
        membership.setUser(user);
        membership.setRole(request.role());
        membership = memberRepository.save(membership);
        return toMemberResponse(membership);
    }

    @Transactional
    public OrganizationMemberResponse updateMemberRole(
            Long orgId, Long actorId, Long targetUserId, UpdateOrganizationMemberRoleRequest request) {
        tenantAccessService.requireRole(orgId, actorId, OrganizationRole.OWNER);
        OrganizationMemberEntity membership = memberRepository.findByOrganizationIdAndUserId(orgId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization member not found"));
        if (membership.getRole() == OrganizationRole.OWNER || request.role() == OrganizationRole.OWNER) {
            throw new IllegalArgumentException("Owner roles cannot be changed through member role management");
        }
        membership.setRole(request.role());
        return toMemberResponse(memberRepository.save(membership));
    }

    @Transactional
    public void removeMember(Long orgId, Long actorId, Long targetUserId) {
        tenantAccessService.requireRole(orgId, actorId, OrganizationRole.OWNER);
        OrganizationMemberEntity membership = memberRepository.findByOrganizationIdAndUserId(orgId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization member not found"));
        if (membership.getRole() == OrganizationRole.OWNER) {
            throw new IllegalArgumentException("An organization owner cannot be removed");
        }
        memberRepository.delete(membership);
    }

    private OrganizationMemberResponse toMemberResponse(OrganizationMemberEntity membership) {
        return new OrganizationMemberResponse(
                membership.getUser().getId(), membership.getUser().getEmail(),
                membership.getUser().getFullName(), membership.getRole(), membership.getJoinedAt());
    }

    @Transactional(readOnly = true)
    public List<OrganizationSummaryResponse> listUserOrganizations(Long userId) {
        return memberRepository.findAllWithOrganizationByUserId(userId).stream()
                .map(m -> new OrganizationSummaryResponse(
                        m.getOrganization().getId(),
                        m.getOrganization().getName(),
                        m.getOrganization().getSlug(),
                        m.getRole(),
                        m.getOrganization().getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrganizationMemberResponse> listMembers(Long orgId, Long userId) {
        tenantAccessService.requireRole(orgId, userId, OrganizationRole.VIEWER);
        return memberRepository.findAllWithUserByOrganizationId(orgId).stream()
                .map(m -> new OrganizationMemberResponse(
                        m.getUser().getId(),
                        m.getUser().getEmail(),
                        m.getUser().getFullName(),
                        m.getRole(),
                        m.getJoinedAt()))
                .toList();
    }
}
