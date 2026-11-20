package com.werkhaus.velvet.event.repository;

import com.werkhaus.velvet.event.domain.EventTable;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventTableRepository extends JpaRepository<EventTable, UUID> {

    List<EventTable> findByEventIdOrderByTableLabel(UUID eventId);

    List<EventTable> findByEventIdIn(Collection<UUID> eventIds);

    Optional<EventTable> findByEventIdAndTableId(UUID eventId, UUID tableId);

    List<EventTable> findByRequestIdOrderByTableLabel(UUID requestId);

    List<EventTable> findByPassIdOrderByTableLabel(UUID passId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from EventTable t where t.requestId = :requestId")
    int freeForRequest(@Param("requestId") UUID requestId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from EventTable t where t.passId = :passId")
    int freeForPass(@Param("passId") UUID passId);
}
