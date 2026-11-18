package com.werkhaus.velvet.common.audit;

import com.werkhaus.velvet.common.error.BusinessRuleException;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The three cross-cutting aspects every service gets:
 * <ul>
 *   <li>{@code @Around} {@link LogExecutionTime}: timing as structured log fields.</li>
 *   <li>{@code @AfterReturning} {@link Audited}: hands audit events to the {@link AuditSink}.
 *       Runs inside the caller's transaction when the service orders its transaction advisor
 *       outside this aspect (see reservation-service config), so audit and change commit together.</li>
 *   <li>{@code @AfterThrowing} on the service layer: logs each {@link BusinessRuleException} once,
 *       with its BR code, for later analytics.</li>
 * </ul>
 */
public final class VelvetAspects {

    private VelvetAspects() {
    }

    @Aspect
    public static class ExecutionTimeAspect {
        private static final Logger log = LoggerFactory.getLogger("velvet.timing");

        @Around("@annotation(timed)")
        public Object time(ProceedingJoinPoint pjp, LogExecutionTime timed) throws Throwable {
            String operation = timed.value().isBlank()
                    ? pjp.getSignature().getDeclaringType().getSimpleName() + "." + pjp.getSignature().getName()
                    : timed.value();
            long start = System.nanoTime();
            String outcome = "ok";
            try {
                return pjp.proceed();
            } catch (Throwable t) {
                outcome = t.getClass().getSimpleName();
                throw t;
            } finally {
                long ms = (System.nanoTime() - start) / 1_000_000;
                log.atInfo()
                        .addKeyValue("operation", operation)
                        .addKeyValue("durationMs", ms)
                        .addKeyValue("outcome", outcome)
                        .log("{} took {} ms", operation, ms);
            }
        }
    }

    @Aspect
    public static class AuditAspect {
        private static final Logger log = LoggerFactory.getLogger("velvet.audit");
        private final ObjectProvider<AuditSink> sink;

        public AuditAspect(ObjectProvider<AuditSink> sink) {
            this.sink = sink;
        }

        @AfterReturning(pointcut = "@annotation(com.werkhaus.velvet.common.audit.Audited)", returning = "result")
        public void audit(JoinPoint jp, Object result) {
            if (!(result instanceof AuditableOutcome outcome)) {
                log.warn("@Audited method {} did not return an AuditableOutcome; nothing audited",
                        jp.getSignature().toShortString());
                return;
            }
            AuditSink target = sink.getIfAvailable();
            for (AuditEvent event : outcome.auditEvents()) {
                if (target != null) {
                    target.record(event);
                }
                log.atInfo()
                        .addKeyValue("entityType", event.entityType())
                        .addKeyValue("entityId", event.entityId())
                        .addKeyValue("from", event.fromState())
                        .addKeyValue("to", event.toState())
                        .addKeyValue("actorType", event.actorType())
                        .log("audit {} {} {} -> {}", event.entityType(), event.entityId(),
                                event.fromState(), event.toState());
            }
        }
    }

    @Aspect
    public static class BusinessRuleRejectionAspect {
        private static final Logger log = LoggerFactory.getLogger("velvet.rules");

        @AfterThrowing(pointcut = "within(com.werkhaus.velvet..service..*)", throwing = "ex")
        public void onRejection(JoinPoint jp, BusinessRuleException ex) {
            if (!ex.markLogged()) {
                return;
            }
            log.atWarn()
                    .addKeyValue("brCode", ex.errorCode().code())
                    .addKeyValue("operation", jp.getSignature().toShortString())
                    .addKeyValue("httpStatus", ex.errorCode().status().value())
                    .log("Business rule {} rejected: {}", ex.errorCode().code(), ex.getMessage());
        }
    }
}
