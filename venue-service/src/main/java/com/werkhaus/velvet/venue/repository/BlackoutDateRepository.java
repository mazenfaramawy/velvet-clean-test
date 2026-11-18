package com.werkhaus.velvet.venue.repository;

import com.werkhaus.velvet.venue.domain.BlackoutDate;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BlackoutDateRepository extends JpaRepository<BlackoutDate, UUID> {

    List<BlackoutDate> findByVenueIdAndDateGreaterThanEqualOrderByDate(UUID venueId, LocalDate from);

    Optional<BlackoutDate> findByVenueIdAndDate(UUID venueId, LocalDate date);

    boolean existsByVenueIdAndDate(UUID venueId, LocalDate date);

    Optional<BlackoutDate> findByIdAndVenueId(UUID id, UUID venueId);
}
