package com.fleetpulse.coreapi.adapters.in.scheduler;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** The tests turn the scheduled jobs off: a job that runs while a test empties the database is a deadlock. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "fleetpulse.scheduling.enabled", havingValue = "true", matchIfMissing = true)
class SchedulingConfig {
}
