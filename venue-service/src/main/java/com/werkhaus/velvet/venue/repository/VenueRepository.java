package com.werkhaus.velvet.venue.repository;

import com.werkhaus.velvet.venue.domain.Venue;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VenueRepository extends JpaRepository<Venue, UUID> {

    Optional<Venue> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Venue> findByOrganizationIdOrderByName(UUID organizationId);

    List<Venue> findByOrganizationIdAndIdInOrderByName(UUID organizationId, Collection<UUID> ids);

    boolean existsByOrganizationIdAndSlug(UUID organizationId, String slug);

    Optional<Venue> findByOrganizationIdAndSlugAndActiveTrue(UUID organizationId, String slug);

    @Query("select v.id from Venue v where v.organizationId = :org and v.id in :ids")
    Set<UUID> findOwnedIds(@Param("org") UUID organizationId, @Param("ids") Collection<UUID> ids);
}
