package com.werkhaus.velvet.event.repository;

import com.werkhaus.velvet.event.domain.EventNotification;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventNotificationRepository extends JpaRepository<EventNotification, UUID> {

    List<EventNotification> findByRequestIdInOrderByCreatedAtAsc(Collection<UUID> requestIds);
}
