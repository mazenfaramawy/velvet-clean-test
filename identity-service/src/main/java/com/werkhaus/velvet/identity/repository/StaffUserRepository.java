package com.werkhaus.velvet.identity.repository;

import com.werkhaus.velvet.common.security.Role;
import com.werkhaus.velvet.identity.domain.StaffStatus;
import com.werkhaus.velvet.identity.domain.StaffUser;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every lookup that serves an org-scoped request takes {@code organizationId}: a user from
 * another organization is simply "not found".
 */
public interface StaffUserRepository extends JpaRepository<StaffUser, UUID> {

    Optional<StaffUser> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<StaffUser> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Query("""
            select u from StaffUser u
            where u.organizationId = :org
              and (:status is null or u.status = :status)
              and (:role is null or u.role = :role)
              and (:q is null or lower(u.fullName) like lower(concat('%', cast(:q as string), '%'))
                              or u.email like lower(concat('%', cast(:q as string), '%')))
            order by u.createdAt desc
            """)
    Page<StaffUser> search(@Param("org") UUID organizationId,
                           @Param("status") StaffStatus status,
                           @Param("role") Role role,
                           @Param("q") String query,
                           Pageable pageable);

    long countByOrganizationIdAndStatus(UUID organizationId, StaffStatus status);
}
