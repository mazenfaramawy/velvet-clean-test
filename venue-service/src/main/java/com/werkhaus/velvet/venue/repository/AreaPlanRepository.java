package com.werkhaus.velvet.venue.repository;

import com.werkhaus.velvet.venue.domain.AreaPlan;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AreaPlanRepository extends JpaRepository<AreaPlan, UUID> {

    /** Size and version of each drawing, without loading the images. */
    @Query("select new com.werkhaus.velvet.venue.repository.AreaPlanMeta(p.areaId, p.widthPx, p.heightPx, p.updatedAt) "
            + "from AreaPlan p where p.venueId = :venueId")
    List<AreaPlanMeta> metaForVenue(@Param("venueId") UUID venueId);

    Optional<AreaPlan> findByAreaId(UUID areaId);
}
