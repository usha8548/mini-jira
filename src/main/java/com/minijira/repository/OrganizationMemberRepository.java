package com.minijira.repository;

import com.minijira.domain.OrganizationMemberEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMemberEntity, Long> {
    Optional<OrganizationMemberEntity> findByOrganizationIdAndUserId(Long organizationId, Long userId);

    boolean existsByOrganizationIdAndUserId(Long organizationId, Long userId);


    @Query("""
            SELECT m FROM OrganizationMemberEntity m
            JOIN FETCH m.organization o
            WHERE m.user.id = :userId
            ORDER BY o.id ASC
            """)
    List<OrganizationMemberEntity> findAllWithOrganizationByUserId(@Param("userId") Long userId);

    @Query("""
            SELECT m FROM OrganizationMemberEntity m
            JOIN FETCH m.user u
            WHERE m.organization.id = :orgId
            ORDER BY u.fullName ASC, u.id ASC
            """)
    List<OrganizationMemberEntity> findAllWithUserByOrganizationId(@Param("orgId") Long orgId);
}
