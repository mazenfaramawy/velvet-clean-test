package com.werkhaus.velvet.common.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The aspects really weave through Spring proxies: audit events reach the sink, rejections propagate. */
class VelvetAspectsTest {

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(VelvetAopAutoConfiguration.class))
            .withUserConfiguration(TestBeans.class);

    @Test
    void auditedMethodWritesItsEventsToTheSink() {
        runner.run(ctx -> {
            ctx.getBean(com.werkhaus.velvet.common.audit.service.SampleService.class).confirm();
            assertThat(ctx.getBean(RecordingSink.class).events)
                    .singleElement()
                    .satisfies(e -> {
                        assertThat(e.fromState()).isEqualTo("REQUESTED");
                        assertThat(e.toState()).isEqualTo("CONFIRMED");
                    });
        });
    }

    @Test
    void failedMethodIsNotAuditedAndRejectionPropagates() {
        runner.run(ctx -> {
            var service = ctx.getBean(com.werkhaus.velvet.common.audit.service.SampleService.class);
            assertThatThrownBy(service::reject).isInstanceOf(BusinessRuleException.class);
            assertThat(ctx.getBean(RecordingSink.class).events).isEmpty();
        });
    }

    @Configuration
    static class TestBeans {
        @Bean
        RecordingSink sink() {
            return new RecordingSink();
        }

        @Bean
        com.werkhaus.velvet.common.audit.service.SampleService sampleService() {
            return new com.werkhaus.velvet.common.audit.service.SampleService();
        }
    }

    static class RecordingSink implements AuditSink {
        final List<AuditEvent> events = new ArrayList<>();

        @Override
        public void record(AuditEvent event) {
            events.add(event);
        }
    }

    record Outcome(List<AuditEvent> auditEvents) implements AuditableOutcome {
        static Outcome of(String from, String to) {
            return new Outcome(List.of(new AuditEvent(UUID.randomUUID(), "Reservation", UUID.randomUUID(),
                    null, "SYSTEM", from, to, "test", Instant.now())));
        }
    }

    static BusinessRuleException br02() {
        return new BusinessRuleException(ErrorCode.BR_02);
    }
}
