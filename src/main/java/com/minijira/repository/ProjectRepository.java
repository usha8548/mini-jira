package com.minijira.repository;

import com.minijira.domain.ProjectEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<ProjectEntity, Long> {
    List<ProjectEntity> findAllByOrganizationIdOrderByIdAsc(Long organizationId);

    Optional<ProjectEntity> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByOrganizationIdAndKeyCodeIgnoreCase(Long organizationId, String keyCode);
}
