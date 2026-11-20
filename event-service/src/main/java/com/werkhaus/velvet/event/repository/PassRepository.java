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

    /** The guest's own pass page: the 256-bit token is the only key. */
    Optional<Pass> findByToken(String token);

    List<Pass> findByEventIdOrderByGuestNameAsc(UUID eventId);

    boolean existsByCode(String code);

    @Query("select coalesce(sum(p.admits), 0) from Pass p where p.eventId = :event and p.status <> com.werkhaus.velvet.event.domain.PassStatus.REVOKED")
    int admitsIssued(@Param("event") UUID eventId);

    @Query("select count(p) > 0 from Pass p where p.eventId = :event and p.guestPhone = :phone and p.status <> com.werkhaus.velvet.event.domain.PassStatus.REVOKED")
    boolean guestHasLivePass(@Param("event") UUID eventId, @Param("phone") String phone);

    /** People inside so far (passes from a cancelled event still count: they did come in). */
    @Query("select coalesce(sum(p.admitted), 0) from Pass p where p.eventId = :event")
    int admitted(@Param("event") UUID eventId);

    List<Pass> findByRequestIdOrderByCreatedAtAsc(UUID requestId);

    List<Pass> findByEventId(UUID eventId);

    List<Pass> findByRequestIdIn(java.util.Collection<UUID> requestIds);

    /** Tickets of one type given out (live passes), for its own limit. */
    @Query("select coalesce(sum(p.admits), 0) from Pass p where p.ticketTypeId = :type and p.status <> com.werkhaus.velvet.event.domain.PassStatus.REVOKED")
    int issuedOfType(@Param("type") UUID ticketTypeId);

    /**
     * BR-11: admits {@code n} more people (m men, f women) on a pass, only while it still has room.
     * The SET clause reads the old row, so the status flips to CHECKED_IN exactly when the last
     * person arrives; two simultaneous scans can never admit more people than the pass holds.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Pass p set p.admitted = p.admitted + :n,
                              p.admittedMale = p.admittedMale + :m,
                              p.admittedFemale = p.admittedFemale + :f,
                              p.status = case when p.admitted + :n = p.admits
                                              then com.werkhaus.velvet.event.domain.PassStatus.CHECKED_IN
                                              else com.werkhaus.velvet.event.domain.PassStatus.ISSUED end,
                              p.checkedInAt = coalesce(p.checkedInAt, :now),
                              p.checkedInBy = :by, p.updatedAt = :now
            where p.id = :id and p.status = com.werkhaus.velvet.event.domain.PassStatus.ISSUED
              and p.admitted + :n <= p.admits
            """)
    int admit(@Param("id") UUID passId, @Param("n") int n, @Param("m") int men, @Param("f") int women,
              @Param("now") Instant now, @Param("by") UUID staffId);
}
