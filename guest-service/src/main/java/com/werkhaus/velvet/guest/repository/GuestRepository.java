package com.werkhaus.velvet.guest.repository;

import com.werkhaus.velvet.guest.domain.Guest;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query is scoped by organization; a guest of another organization does not exist. */
public interface GuestRepository extends JpaRepository<Guest, UUID> {

    Optional<Guest> findByIdAndOrganizationId(UUID id, UUID organizationId);

    /** Row lock for counter updates: two no-shows landing together both count. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Guest g where g.id = :id and g.organizationId = :org")
    Optional<Guest> lockByIdAndOrganizationId(@Param("id") UUID id, @Param("org") UUID organizationId);

    Optional<Guest> findByOrganizationIdAndPhone(UUID organizationId, String phone);

    /**
     * BR-12 find-or-create without races: two bookings from the same new phone at the same moment
     * produce one profile. Returns 1 if inserted, 0 if the phone already had a profile.
     */
    @Modifying
    @Query(value = """
            insert into guest (id, organization_id, full_name, phone_e164, email, visit_count, no_show_count,
                               blacklisted, created_at, updated_at)
            values (:id, :org, :name, :phone, :email, 0, 0, false, :now, :now)
            on conflict (organization_id, phone_e164) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("org") UUID organizationId, @Param("name") String fullName,
                       @Param("phone") String phone, @Param("email") String email, @Param("now") Instant now);

    @Query(value = """
            select g from Guest g left join g.category c
            where g.organizationId = :org
              and (:blacklisted is null or g.blacklisted = :blacklisted)
              and (:categoryId is null or c.id = :categoryId)
              and (:tagId is null or exists (select 1 from Guest g2 join g2.tags t where g2 = g and t.id = :tagId))
              and (:name is null or lower(g.fullName) like lower(concat('%', cast(:name as string), '%')))
              and (:digits is null or g.phone like concat('%', cast(:digits as string), '%'))
            order by lower(g.fullName)
            """,
            countQuery = """
            select count(g) from Guest g left join g.category c
            where g.organizationId = :org
              and (:blacklisted is null or g.blacklisted = :blacklisted)
              and (:categoryId is null or c.id = :categoryId)
              and (:tagId is null or exists (select 1 from Guest g2 join g2.tags t where g2 = g and t.id = :tagId))
              and (:name is null or lower(g.fullName) like lower(concat('%', cast(:name as string), '%')))
              and (:digits is null or g.phone like concat('%', cast(:digits as string), '%'))
            """)
    Page<Guest> search(@Param("org") UUID organizationId,
                       @Param("name") String name,
                       @Param("digits") String phoneDigits,
                       @Param("categoryId") UUID categoryId,
                       @Param("tagId") UUID tagId,
                       @Param("blacklisted") Boolean blacklisted,
                       Pageable pageable);
}
