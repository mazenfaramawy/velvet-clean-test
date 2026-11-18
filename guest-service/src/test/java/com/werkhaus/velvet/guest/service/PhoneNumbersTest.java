package com.werkhaus.velvet.guest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.BusinessRuleException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** BR-12: every way an Egyptian guest writes their number becomes the same E.164 key. */
class PhoneNumbersTest {

    final PhoneNumbers phones = new PhoneNumbers("EG");

    @ParameterizedTest
    @ValueSource(strings = {
            "01001234567",
            "0100 123 4567",
            "0100-123-4567",
            "+201001234567",
            "+20 100 123 4567",
            "00201001234567",
            "201001234567",
            " (0100) 123 4567 "})
    void egyptianFormatsNormalizeToOneKey(String raw) {
        assertThat(phones.normalize(raw)).isEqualTo("+201001234567");
    }

    @Test
    void foreignNumbersKeepTheirCountry() {
        assertThat(phones.normalize("+971 50 123 4567")).isEqualTo("+971501234567");
        assertThat(phones.normalize("+44 7911 123456")).isEqualTo("+447911123456");
        assertThat(phones.normalize("00966501234567")).isEqualTo("+966501234567");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"123", "abc", "0100", "+20 999", "010012345678901234"})
    void invalidNumbersAreRejectedWithBr12(String raw) {
        assertThatThrownBy(() -> phones.normalize(raw))
                .isInstanceOf(BusinessRuleException.class)
                .satisfies(e -> assertThat(((BusinessRuleException) e).errorCode().code()).isEqualTo("BR-12"));
    }

    @Test
    void numbersAreMaskedForLogs() {
        assertThat(PhoneNumbers.mask("+201001234567")).isEqualTo("+20*******567");
    }
}
