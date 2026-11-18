package com.werkhaus.velvet.guest.repository;

import com.werkhaus.velvet.guest.domain.AuditLogEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLogEntry, UUID> {

    List<AuditLogEntry> findByEntityIdOrderByAtAsc(UUID entityId);
}
