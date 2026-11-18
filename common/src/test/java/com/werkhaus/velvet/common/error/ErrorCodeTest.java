package com.werkhaus.velvet.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ErrorCodeTest {

    @Test
    void allFourteenBusinessRulesExistWithSpecIds() {
        assertThat(Arrays.stream(ErrorCode.values()).filter(ErrorCode::isBusinessRule).map(ErrorCode::code))
                .containsExactly("BR-01", "BR-02", "BR-03", "BR-04", "BR-05", "BR-06", "BR-07",
                        "BR-08", "BR-09", "BR-10", "BR-11", "BR-12", "BR-13", "BR-14");
    }

    @Test
    void businessRuleStatusesMatchTheSpec() {
        assertThat(ErrorCode.BR_01.status().value()).isEqualTo(400);
        assertThat(ErrorCode.BR_02.status().value()).isEqualTo(409);
        assertThat(ErrorCode.BR_03.status().value()).isEqualTo(409);
        assertThat(ErrorCode.BR_04.status().value()).isEqualTo(400);
        assertThat(ErrorCode.BR_05.status().value()).isEqualTo(400);
        assertThat(ErrorCode.BR_06.status().value()).isEqualTo(403);
        assertThat(ErrorCode.BR_07.status().value()).isEqualTo(409);
        assertThat(ErrorCode.BR_08.status().value()).isEqualTo(409);
        assertThat(ErrorCode.BR_10.status().value()).isEqualTo(400);
        assertThat(ErrorCode.BR_11.status().value()).isEqualTo(409);
        assertThat(ErrorCode.BR_12.status().value()).isEqualTo(400);
        assertThat(ErrorCode.BR_13.status().value()).isEqualTo(409);
        assertThat(ErrorCode.BR_14.status().value()).isEqualTo(403);
    }

    @Test
    void businessRuleExceptionRejectsNonRuleCodes() {
        assertThatThrownBy(() -> new BusinessRuleException(ErrorCode.NOT_FOUND))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectionIsMarkedLoggedOnlyOnce() {
        BusinessRuleException ex = new BusinessRuleException(ErrorCode.BR_02);
        assertThat(ex.markLogged()).isTrue();
        assertThat(ex.markLogged()).isFalse();
    }
}
