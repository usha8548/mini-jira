package com.minijira.repository;

import com.minijira.domain.OrganizationInvitationEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface OrganizationInvitationRepository extends JpaRepository<OrganizationInvitationEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from OrganizationInvitationEntity i where i.tokenHash = :tokenHash and i.acceptedAt is null")
    Optional<OrganizationInvitationEntity> findPendingByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    List<OrganizationInvitationEntity> findAllByOrganizationIdAndEmailIgnoreCaseAndAcceptedAtIsNull(
            Long organizationId, String email);
}
