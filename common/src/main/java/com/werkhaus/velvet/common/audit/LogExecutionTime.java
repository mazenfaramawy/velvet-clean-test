package com.werkhaus.velvet.common.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Logs how long the annotated method took, as structured fields {@code operation} and
 * {@code durationMs}. Used on hot paths such as availability search and approvals.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LogExecutionTime {

    /** Logical operation name; defaults to {@code ClassName.method}. */
    String value() default "";
}
