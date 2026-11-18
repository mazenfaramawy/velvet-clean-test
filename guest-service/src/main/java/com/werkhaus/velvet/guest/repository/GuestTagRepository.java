package com.werkhaus.velvet.guest.repository;

import com.werkhaus.velvet.guest.domain.GuestTag;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuestTagRepository extends JpaRepository<GuestTag, UUID> {

    List<GuestTag> findByOrganizationIdOrderByNameAsc(UUID organizationId);

    Optional<GuestTag> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<GuestTag> findByOrganizationIdAndIdIn(UUID organizationId, Collection<UUID> ids);

    boolean existsByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);
}
