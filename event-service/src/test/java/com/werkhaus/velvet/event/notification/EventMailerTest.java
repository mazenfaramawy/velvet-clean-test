package com.werkhaus.velvet.event.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.werkhaus.velvet.event.domain.Event;
import com.werkhaus.velvet.event.domain.EventRequest;
import com.werkhaus.velvet.event.domain.Gender;
import com.werkhaus.velvet.event.domain.Pass;
import com.werkhaus.velvet.event.repository.EventNotificationRepository;
import com.werkhaus.velvet.event.repository.EventRepository;
import com.werkhaus.velvet.event.repository.EventRequestRepository;
import com.werkhaus.velvet.event.repository.EventTableRepository;
import com.werkhaus.velvet.event.repository.PassRepository;
import com.werkhaus.velvet.event.repository.TicketTypeRepository;
import com.werkhaus.velvet.event.service.QrCodes;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

/** Who gets which email, and that guest-typed text can't inject HTML. */
class EventMailerTest {

    final Event event = new Event(UUID.randomUUID(), UUID.randomUUID(), "Lune Rooftop", "Nile Sessions", null,
            LocalDate.of(2026, 11, 20), LocalTime.of(22, 0), LocalTime.of(2, 0), "Africa/Cairo", 100, null);
    final PassRepository passes = mock(PassRepository.class);
    @SuppressWarnings("unchecked")
    final EventMailer mailer = new EventMailer(mock(EventRequestRepository.class), mock(EventRepository.class), passes,
            mock(EventNotificationRepository.class), mock(TicketTypeRepository.class), mock(EventTableRepository.class),
            (ObjectProvider<JavaMailSender>) mock(ObjectProvider.class), true,
            "Velvet <no-reply@velvet.test>", "https://book.example.com/", Clock.systemUTC());

    EventRequest group() {
        EventRequest r = new EventRequest(event, UUID.randomUUID(), "Seif <script>", "+201112255411", "seif@example.com", Gender.MALE, null);
        r.addGuest("Nour", null, "nour@example.com", Gender.FEMALE);
        r.addGuest("Omar", null, null, Gender.MALE);
        return r;
    }

    @Test
    void approvalSendsTheHostEveryPassAndFriendsTheirOwn() {
        EventRequest r = group();
        List<Pass> ps = List.of(
                Pass.forPerson(event, r, null, r.getHostName(), r.getHostPhone(), r.getHostEmail(), Gender.MALE, null),
                Pass.forPerson(event, r, null, "Nour", null, "nour@example.com", Gender.FEMALE, null),
                Pass.forPerson(event, r, null, "Omar", null, null, Gender.MALE, null));
        when(passes.findByRequestIdOrderByCreatedAtAsc(r.getId())).thenReturn(ps);

        List<EventMailer.Message> out = mailer.compose(RequestMail.Kind.APPROVED, r, event);
        assertThat(out).extracting(EventMailer.Message::to).containsExactly("seif@example.com", "nour@example.com");
        assertThat(out.get(0).passes()).hasSize(3);
        assertThat(out.get(1).passes()).extracting(Pass::getGuestName).containsExactly("Nour");
        assertThat(mailer.passLink(ps.get(1))).isEqualTo("https://book.example.com/pass/" + ps.get(1).getToken());
    }

    @Test
    void guestTextIsEscaped() {
        EventRequest r = group();
        String html = mailer.html(mailer.compose(RequestMail.Kind.REQUEST_RECEIVED, r, event).get(0), event);
        assertThat(html).contains("Seif &lt;script&gt;").doesNotContain("<script>");
        assertThat(html).contains("Friday 20 November, 22:00&ndash;02:00");
    }

    @Test
    void rejectionCarriesTheReason() {
        EventRequest r = group();
        r.reject(null, java.time.Instant.now(), "We're at capacity.");
        EventMailer.Message m = mailer.compose(RequestMail.Kind.REJECTED, r, event).get(0);
        assertThat(m.subject()).isEqualTo("Nile Sessions: about your request");
        assertThat(m.intro()).endsWith("We're at capacity.");
    }

    @Test
    void qrCodesRenderAsPngForEmail() {
        byte[] png = QrCodes.png("VELVET-PASS:abc", 8);
        assertThat(png).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
    }
}
