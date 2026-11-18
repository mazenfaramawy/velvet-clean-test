package com.werkhaus.velvet.venue.repository;

import com.werkhaus.velvet.venue.domain.Area;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AreaRepository extends JpaRepository<Area, UUID> {

    Optional<Area> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Area> findByVenueIdOrderBySortOrderAscNameAsc(UUID venueId);

    boolean existsByVenueIdAndNameIgnoreCase(UUID venueId, String name);
}
