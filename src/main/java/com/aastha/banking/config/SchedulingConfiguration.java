package com.aastha.banking.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables scheduled jobs such as the daily interest accrual unless disabled by config. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.interest.accrual.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfiguration {

}
