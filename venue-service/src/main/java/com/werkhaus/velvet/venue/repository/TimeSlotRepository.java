package com.werkhaus.velvet.venue.repository;

import com.werkhaus.velvet.venue.domain.TimeSlot;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimeSlotRepository extends JpaRepository<TimeSlot, UUID> {

    Optional<TimeSlot> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<TimeSlot> findByVenueIdOrderBySortOrderAscStartTimeAsc(UUID venueId);

    List<TimeSlot> findByVenueIdAndActiveTrueOrderByStartTimeAsc(UUID venueId);
}
