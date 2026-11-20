package com.werkhaus.velvet.event.repository;

import com.werkhaus.velvet.event.domain.TicketType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketTypeRepository extends JpaRepository<TicketType, UUID> {

    List<TicketType> findByEventIdOrderBySortOrderAscCreatedAtAsc(UUID eventId);

    Optional<TicketType> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByEventIdAndActiveTrue(UUID eventId);
}
