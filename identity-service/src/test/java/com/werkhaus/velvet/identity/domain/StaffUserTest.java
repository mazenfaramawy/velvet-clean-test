package com.werkhaus.velvet.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.ApiException;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StaffUserTest {

    final UUID org = UUID.randomUUID();
    final UUID v1 = UUID.randomUUID();
    final UUID v2 = UUID.randomUUID();

    StaffUser pending() {
        return StaffUser.pendingAgent(org, "a@b.test", "hash", "Agent", null);
    }

    @Test
    void signUpStartsPending() {
        assertThat(pending().getStatus()).isEqualTo(StaffStatus.PENDING);
    }

    @Test
    void approvalActivatesOnce() {
        StaffUser u = pending();
        u.approve(UUID.randomUUID(), Instant.now());
        assertThat(u.getStatus()).isEqualTo(StaffStatus.ACTIVE);
        assertThat(u.getApprovedAt()).isNotNull();
        assertThatThrownBy(() -> u.approve(UUID.randomUUID(), Instant.now())).isInstanceOf(ApiException.class);
    }

    @Test
    void deactivationBumpsTokenVersionAndCanBeUndone() {
        StaffUser u = pending();
        u.approve(UUID.randomUUID(), Instant.now());
        int before = u.getTokenVersion();
        u.deactivate();
        assertThat(u.getStatus()).isEqualTo(StaffStatus.DEACTIVATED);
        assertThat(u.getTokenVersion()).isEqualTo(before + 1);
        assertThatThrownBy(u::deactivate).isInstanceOf(ApiException.class);
        u.reactivate();
        assertThat(u.getStatus()).isEqualTo(StaffStatus.ACTIVE);
    }

    @Test
    void venueAssignmentReplacesTheSet() {
        StaffUser u = pending();
        u.assignVenues(Set.of(v1));
        u.assignVenues(Set.of(v2));
        assertThat(u.venueIds()).containsExactly(v2);
        u.assignVenues(Set.of(v1, v2));
        assertThat(u.venueIds()).containsExactlyInAnyOrder(v1, v2);
    }

    @Test
    void adminsAreNeverAssignedVenues() {
        StaffUser admin = StaffUser.admin(org, "x@y.test", "h", "Admin", null);
        assertThatThrownBy(() -> admin.assignVenues(Set.of(v1))).isInstanceOf(ApiException.class);
    }
}
