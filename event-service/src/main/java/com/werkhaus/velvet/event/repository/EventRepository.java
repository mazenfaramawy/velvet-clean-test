package com.werkhaus.velvet.event.repository;

import com.werkhaus.velvet.event.domain.Event;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, UUID> {

    Optional<Event> findByIdAndOrganizationId(UUID id, UUID organizationId);

    /** Row lock while issuing passes, so capacity can't be oversold by concurrent issuing. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id and e.organizationId = :org")
    Optional<Event> lock(@Param("id") UUID id, @Param("org") UUID organizationId);

    List<Event> findByOrganizationIdAndVenueIdAndEventDateGreaterThanEqualOrderByStartsAt(UUID org, UUID venueId, LocalDate from);

    /** The public page. Slugs are unique across organizations. */
    Optional<Event> findBySlug(String slug);

    boolean existsBySlug(String slug);

    /** Row lock for public requests, which know the event but not yet a user or organization. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> lockById(@Param("id") UUID id);
}
