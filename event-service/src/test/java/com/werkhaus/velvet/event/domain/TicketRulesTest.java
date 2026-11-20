package com.werkhaus.velvet.event.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Door rules, ticket types, passcodes and pay-at-the-door. */
class TicketRulesTest {

    final Event event = new Event(UUID.randomUUID(), UUID.randomUUID(), "Rec Room", "Friday", null,
            LocalDate.of(2026, 11, 20), LocalTime.of(22, 0), LocalTime.of(3, 0), "Africa/Cairo", 300, null);

    @Test
    void genderRules() {
        assertThat(GenderRule.NONE.refusal(4, 0)).isNull();
        assertThat(GenderRule.MIXED.refusal(2, 0)).as("all-male group").isNotNull();
        assertThat(GenderRule.MIXED.refusal(0, 3)).as("all-female group is fine").isNull();
        assertThat(GenderRule.MIXED.refusal(3, 1)).isNull();
        assertThat(GenderRule.FEMALE_MAJORITY.refusal(2, 2)).isNull();
        assertThat(GenderRule.FEMALE_MAJORITY.refusal(3, 2)).isNotNull();
    }

    @Test
    void eventRules() {
        event.configureRules("egp", 23, GenderRule.MIXED);
        assertThat(event.getCurrency()).isEqualTo("EGP");
        assertThat(event.getMinAge()).isEqualTo(23);
        assertThatThrownBy(() -> event.configureRules("EURO", null, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> event.configureRules(null, 120, null)).isInstanceOf(ApiException.class);
    }

    @Test
    void ticketTypes() {
        TicketType tier = new TicketType(event, " Tier ", null, new BigDecimal("800"), 0, 10, false, 0);
        assertThat(tier.getName()).isEqualTo("Tier");
        assertThat(tier.getPrice()).isEqualByComparingTo("800.00");
        assertThat(tier.getCapacity()).as("0 means no own limit").isNull();
        assertThat(tier.isFree()).isFalse();
        tier.update(null, null, null, 50, null, null, null, 10);
        assertThat(tier.getCapacity()).isEqualTo(50);
        assertThatThrownBy(() -> tier.update(null, null, null, 5, null, null, null, 10))
                .as("below tickets already given out").isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tier.update(null, null, new BigDecimal("-1"), null, null, null, null, 0)).isInstanceOf(ApiException.class);
        assertThat(new TicketType(event, "FOC", null, BigDecimal.ZERO, null, 10, true, 1).isFree()).isTrue();
    }

    @Test
    void passcodes() {
        TicketType guestList = new TicketType(event, "Guest list", null, BigDecimal.ZERO, null, 4, true, 0);
        Passcode c = new Passcode(event, guestList, " dj mondy ", "Mondy's list", 0);
        assertThat(c.getCode()).isEqualTo("DJ-MONDY");
        assertThat(c.getMaxUses()).as("0 means unlimited").isNull();
        assertThat(c.usable()).isTrue();
        c.update(null, null, false);
        assertThat(c.usable()).isFalse();
    }

    @Test
    void payAtTheDoor() {
        EventRequest free = new EventRequest(event, null, "Nour", "+201001234567", "n@example.com", Gender.FEMALE, null);
        free.price(null, null, BigDecimal.ZERO, false);
        assertThat(free.getPaymentStatus()).isEqualTo(PaymentStatus.NONE);
        assertThatThrownBy(() -> free.markPaid(null, Instant.now())).isInstanceOf(ApiException.class);

        EventRequest paid = new EventRequest(event, null, "Seif", "+201112255411", "s@example.com", Gender.MALE, null);
        paid.price(UUID.randomUUID(), null, new BigDecimal("1600"), true);
        assertThat(paid.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        paid.markPaid(UUID.randomUUID(), Instant.now());
        assertThat(paid.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThatThrownBy(() -> paid.markPaid(null, Instant.now())).isInstanceOf(ApiException.class);
        paid.markUnpaid();
        assertThat(paid.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(paid.getPaidAt()).isNull();
    }

    @Test
    void aTicketPassCarriesItsPrice() {
        TicketType tier = new TicketType(event, "Tier", null, new BigDecimal("800"), null, 10, false, 0);
        EventRequest r = new EventRequest(event, null, "Seif", "+201112255411", "s@example.com", Gender.MALE, null);
        Pass p = Pass.forPerson(event, r, null, "Seif", null, null, Gender.MALE, tier, null);
        assertThat(p.getTicketTypeId()).isEqualTo(tier.getId());
        assertThat(p.getPrice()).isEqualByComparingTo("800");
        Pass group = new Pass(event, null, "Promoter", null, null, 3, null).ticket(tier);
        assertThat(group.getPrice()).as("a hand-issued group pass").isEqualByComparingTo("2400");
    }
}
