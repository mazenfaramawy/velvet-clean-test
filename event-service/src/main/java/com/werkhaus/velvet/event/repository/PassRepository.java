package com.werkhaus.velvet.event.repository;

import com.werkhaus.velvet.event.domain.Pass;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PassRepository extends JpaRepository<Pass, UUID> {

    Optional<Pass> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Pass> findByTokenAndOrganizationId(String token, UUID organizationId);

    Optional<Pass> findByCodeAndOrganizationId(String code, UUID organizationId);

    List<Pass> findByEventIdOrderByGuestNameAsc(UUID eventId);

    boolean existsByCode(String code);

    @Query("select coalesce(sum(p.admits), 0) from Pass p where p.eventId = :event and p.status <> com.werkhaus.velvet.event.domain.PassStatus.REVOKED")
    int admitsIssued(@Param("event") UUID eventId);

    @Query("select count(p) > 0 from Pass p where p.eventId = :event and p.guestPhone = :phone and p.status <> com.werkhaus.velvet.event.domain.PassStatus.REVOKED")
    boolean guestHasLivePass(@Param("event") UUID eventId, @Param("phone") String phone);

    /**
     * BR-11: the scan that wins. Moves ISSUED → CHECKED_IN only if it is still ISSUED; two scans of
     * the same QR at the same instant cannot both get 1.
     */
    @Modifying(clearAutomatically = true)
    @Query("""
            update Pass p set p.status = com.werkhaus.velvet.event.domain.PassStatus.CHECKED_IN,
                              p.checkedInAt = :now, p.checkedInBy = :by, p.updatedAt = :now
            where p.id = :id and p.status = com.werkhaus.velvet.event.domain.PassStatus.ISSUED
            """)
    int checkInOnce(@Param("id") UUID passId, @Param("now") Instant now, @Param("by") UUID staffId);
}
