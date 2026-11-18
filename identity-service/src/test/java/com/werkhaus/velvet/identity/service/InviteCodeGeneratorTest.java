package com.werkhaus.velvet.identity.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InviteCodeGeneratorTest {

    @Test
    void codesAreTenUnambiguousCharactersAndDoNotRepeat() {
        InviteCodeService service = new InviteCodeService(null, null, null);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 5_000; i++) {
            String code = service.generate();
            assertThat(code).hasSize(10).matches("[23456789ABCDEFGHJKMNPQRSTVWXYZ]{10}");
            seen.add(code);
        }
        assertThat(seen).hasSize(5_000);
    }
}
