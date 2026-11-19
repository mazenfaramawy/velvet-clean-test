package com.werkhaus.velvet.reservation.repository;

import com.werkhaus.velvet.reservation.domain.MessageTemplate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageTemplateRepository extends JpaRepository<MessageTemplate, UUID> {

    List<MessageTemplate> findByOrganizationIdOrderByTitleAsc(UUID organizationId);

    Optional<MessageTemplate> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
