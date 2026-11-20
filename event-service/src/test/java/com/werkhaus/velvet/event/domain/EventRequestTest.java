package com.werkhaus.velvet.event.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A group request: who is in it, and its one-way decision. */
class EventRequestTest {

    final Event event = new Event(UUID.randomUUID(), UUID.randomUUID(), "Lune", "Nile Sessions", null,
            LocalDate.of(2026, 11, 20), LocalTime.of(22, 0), LocalTime.of(2, 0), "Africa/Cairo", 100, null);

    EventRequest request() {
        return new EventRequest(event, UUID.randomUUID(), "Seif", "+201112255411", "seif@example.com", Gender.MALE, " Birthday ");
    }

    @Test
    void theHostCountsAsTheFirstPerson() {
        EventRequest r = request();
        assertThat(r.getPartySize()).isEqualTo(1);
        r.addGuest("Nour", "", null, Gender.FEMALE);
        r.addGuest("Omar", "01001234567", "omar@example.com", Gender.MALE);
        assertThat(r.getPartySize()).isEqualTo(3);
        assertThat(r.men()).isEqualTo(2);
        assertThat(r.women()).isEqualTo(1);
        assertThat(r.getGuests().get(0).getPhone()).as("blank phone is no phone").isNull();
        assertThat(r.getGuests().get(1).getPosition()).isEqualTo(2);
        assertThat(r.getNote()).isEqualTo("Birthday");
        assertThat(r.getCode()).matches("^[0-9A-HJKMNP-TV-Z]{8}$");
    }

    @Test
    void aGroupHasAtMostTwentyPeople() {
        EventRequest r = request();
        for (int i = 1; i < EventRequest.MAX_PARTY; i++) {
            r.addGuest("Friend " + i, null, null, Gender.MALE);
        }
        assertThat(r.getPartySize()).isEqualTo(EventRequest.MAX_PARTY);
        assertThatThrownBy(() -> r.addGuest("One more", null, null, Gender.FEMALE)).isInstanceOf(ApiException.class);
    }

    @Test
    void aDecisionIsFinal() {
        EventRequest approved = request();
        approved.approve(UUID.randomUUID(), Instant.now());
        assertThat(approved.getStatus()).isEqualTo(EventRequestStatus.APPROVED);
        assertThatThrownBy(() -> approved.reject(null, Instant.now(), "no")).isInstanceOf(ApiException.class);

        EventRequest rejected = request();
        rejected.reject(UUID.randomUUID(), Instant.now(), "  At capacity.  ");
        assertThat(rejected.getDecisionReason()).isEqualTo("At capacity.");
        assertThatThrownBy(() -> rejected.approve(null, Instant.now())).isInstanceOf(ApiException.class);
    }

    @Test
    void everyPersonGetsTheirOwnOnePersonPass() {
        EventRequest r = request();
        Pass p = Pass.forPerson(event, r, null, "Nour", null, null, Gender.FEMALE, null);
        assertThat(p.getAdmits()).isEqualTo(1);
        assertThat(p.getRequestId()).isEqualTo(r.getId());
        assertThat(p.getGender()).isEqualTo(Gender.FEMALE);
        assertThat(p.getGuestId()).as("no phone, no profile").isNull();
    }
}
