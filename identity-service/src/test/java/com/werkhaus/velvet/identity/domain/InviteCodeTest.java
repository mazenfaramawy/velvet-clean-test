package com.werkhaus.velvet.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InviteCodeTest {

    final Instant now = Instant.parse("2026-11-18T12:00:00Z");

    @Test
    void typedCodesAreForgiving() {
        assertThat(InviteCode.normalize(" demo-join-26 ")).isEqualTo("DEMOJOIN26");
        assertThat(InviteCode.display("ABCDE23456")).isEqualTo("ABCDE-23456");
    }

    @Test
    void usableUntilExpiredRevokedOrUsedUp() {
        InviteCode open = new InviteCode(UUID.randomUUID(), "AAAAA22222", null, null, null, UUID.randomUUID());
        assertThat(open.isUsableAt(now)).isTrue();

        InviteCode expired = new InviteCode(UUID.randomUUID(), "AAAAA33333", null, null, now.minusSeconds(1), UUID.randomUUID());
        assertThat(expired.isUsableAt(now)).isFalse();

        InviteCode revoked = new InviteCode(UUID.randomUUID(), "AAAAA44444", null, null, null, UUID.randomUUID());
        revoked.revoke(now);
        assertThat(revoked.isUsableAt(now)).isFalse();
    }
}
