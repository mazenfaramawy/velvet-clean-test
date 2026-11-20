package com.werkhaus.velvet.event.repository;

import com.werkhaus.velvet.event.domain.Passcode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasscodeRepository extends JpaRepository<Passcode, UUID> {

    List<Passcode> findByEventIdOrderByCreatedAtAsc(UUID eventId);

    Optional<Passcode> findByEventIdAndCode(UUID eventId, String code);

    Optional<Passcode> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByEventIdAndCode(UUID eventId, String code);

    /** Takes one use, only while the code is active and under its limit (simultaneous requests can't overshoot). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Passcode c set c.uses = c.uses + 1
            where c.id = :id and c.active = true and (c.maxUses is null or c.uses < c.maxUses)
            """)
    int use(@Param("id") UUID id);

    /** A rejected request gives its use back. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Passcode c set c.uses = c.uses - 1 where c.id = :id and c.uses > 0")
    int release(@Param("id") UUID id);
}
