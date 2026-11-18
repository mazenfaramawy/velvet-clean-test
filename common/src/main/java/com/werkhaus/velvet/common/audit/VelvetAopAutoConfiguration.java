package com.werkhaus.velvet.common.audit;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@AutoConfiguration
@ConditionalOnClass(name = "org.aspectj.lang.annotation.Aspect")
@EnableAspectJAutoProxy
public class VelvetAopAutoConfiguration {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    VelvetAspects.ExecutionTimeAspect executionTimeAspect() {
        return new VelvetAspects.ExecutionTimeAspect();
    }

    @Bean
    VelvetAspects.AuditAspect auditAspect(ObjectProvider<AuditSink> sink) {
        return new VelvetAspects.AuditAspect(sink);
    }

    @Bean
    VelvetAspects.BusinessRuleRejectionAspect businessRuleRejectionAspect() {
        return new VelvetAspects.BusinessRuleRejectionAspect();
    }
}
