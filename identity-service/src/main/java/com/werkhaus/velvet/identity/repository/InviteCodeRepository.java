package com.werkhaus.velvet.identity.repository;

import com.werkhaus.velvet.identity.domain.InviteCode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InviteCodeRepository extends JpaRepository<InviteCode, UUID> {

    Optional<InviteCode> findByCode(String code);

    boolean existsByCode(String code);

    Optional<InviteCode> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<InviteCode> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    /**
     * Atomically consumes one use. Returns 0 if the code was revoked, expired or used up in the
     * meantime, so two sign-ups racing for the last use cannot both succeed.
     */
    @Modifying
    @Query("""
            update InviteCode c set c.uses = c.uses + 1
            where c.id = :id and c.revokedAt is null
              and (c.expiresAt is null or c.expiresAt > :now)
              and (c.maxUses is null or c.uses < c.maxUses)
            """)
    int consumeOne(@Param("id") UUID id, @Param("now") Instant now);
}
