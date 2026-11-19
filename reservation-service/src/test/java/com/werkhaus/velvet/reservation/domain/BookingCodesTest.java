package com.werkhaus.velvet.reservation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BookingCodesTest {

    @Test
    void codesAreEightUnambiguousCharactersAndUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 20_000; i++) {
            String code = BookingCodes.next();
            assertThat(code).matches("^[0-9A-HJKMNP-TV-Z]{8}$");
            seen.add(code);
        }
        assertThat(seen).hasSize(20_000);
    }

    @Test
    void typedCodesAreForgiving() {
        assertThat(BookingCodes.normalize(" k7mo-3pql ")).isEqualTo("K7M03PQ1");
    }
}
