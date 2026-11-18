package com.werkhaus.velvet.common.audit;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * Orders the transaction advisor <b>outside</b> the {@code @Audited} aspect (order 0 vs. lowest),
 * so the audit row is written inside the same transaction as the change it describes: both
 * commit or neither does.
 */
@AutoConfiguration(before = TransactionAutoConfiguration.class)
@ConditionalOnClass(PlatformTransactionManager.class)
@EnableTransactionManagement(proxyTargetClass = true, order = 0)
public class VelvetTransactionAutoConfiguration {
}
