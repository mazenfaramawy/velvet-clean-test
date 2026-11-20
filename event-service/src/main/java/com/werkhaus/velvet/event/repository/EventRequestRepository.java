package com.werkhaus.velvet.event.repository;

import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.EventRequestStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRequestRepository extends JpaRepository<EventRequest, UUID> {

    @EntityGraph(attributePaths = "guests")
    Optional<EventRequest> findByIdAndOrganizationId(UUID id, UUID organizationId);

    /** For the email sender, which runs after commit with no user. */
    @EntityGraph(attributePaths = "guests")
    @Query("select r from EventRequest r where r.id = :id")
    Optional<EventRequest> findWithGuests(@Param("id") UUID id);

    @EntityGraph(attributePaths = "guests")
    List<EventRequest> findByEventIdOrderByCreatedAtAsc(UUID eventId);

    @EntityGraph(attributePaths = "guests")
    List<EventRequest> findByEventIdAndStatusOrderByCreatedAtAsc(UUID eventId, EventRequestStatus status);

    long countByEventIdAndStatus(UUID eventId, EventRequestStatus status);

    boolean existsByCode(String code);

    /** One live request per phone per event (also a unique index). */
    @Query("""
            select count(r) > 0 from EventRequest r where r.eventId = :event and r.hostPhone = :phone
              and r.status in (com.werkhaus.velvet.event.domain.EventRequestStatus.PENDING,
                               com.werkhaus.velvet.event.domain.EventRequestStatus.APPROVED)
            """)
    boolean hasLiveRequest(@Param("event") UUID eventId, @Param("phone") String phone);

    /** People waiting for a decision, so the public page doesn't over-promise places. */
    @Query("""
            select coalesce(sum(r.partySize), 0) from EventRequest r where r.eventId = :event
              and r.status = com.werkhaus.velvet.event.domain.EventRequestStatus.PENDING
            """)
    int peoplePending(@Param("event") UUID eventId);
}
