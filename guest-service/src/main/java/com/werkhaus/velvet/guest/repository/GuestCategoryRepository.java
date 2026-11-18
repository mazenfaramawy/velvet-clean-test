package com.werkhaus.velvet.guest.repository;

import com.werkhaus.velvet.guest.domain.GuestCategory;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuestCategoryRepository extends JpaRepository<GuestCategory, UUID> {

    List<GuestCategory> findByOrganizationIdOrderBySortOrderAscNameAsc(UUID organizationId);

    Optional<GuestCategory> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);
}
