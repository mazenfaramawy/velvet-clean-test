package com.werkhaus.velvet.venue.repository;

import com.werkhaus.velvet.venue.domain.DiningTable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiningTableRepository extends JpaRepository<DiningTable, UUID> {

    Optional<DiningTable> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<DiningTable> findByVenueIdOrderBySortOrderAscLabelAsc(UUID venueId);

    List<DiningTable> findByVenueIdAndActiveTrueOrderBySortOrderAscLabelAsc(UUID venueId);

    boolean existsByVenueIdAndLabelIgnoreCase(UUID venueId, String label);

    long countByAreaIdAndActiveTrue(UUID areaId);
}
