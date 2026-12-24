package com.fleetpulse.assistant.adapters.in.scheduler;

import com.fleetpulse.assistant.application.port.out.DailyReportFacts;
import com.fleetpulse.assistant.application.port.out.DailyReportOutbox;
import com.fleetpulse.assistant.application.usecase.DailyReportText;
import java.time.LocalDate;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Schedules the daily fleet report retries until every account of the previous day is queued.
 */
@Component
public final class DailyReportJob {
    private static final Logger LOG = LoggerFactory.getLogger(DailyReportJob.class);
    private static final String ZONE = "America/Guayaquil";
    private final DailyReportFacts facts;
    private final DailyReportText renderer;
    private final DailyReportOutbox outbox;

    public DailyReportJob(DailyReportFacts facts, DailyReportText renderer, DailyReportOutbox outbox) {
        this.facts = facts;
        this.renderer = renderer;
        this.outbox = outbox;
    }

    @Scheduled(cron = "0 0/30 7-22 * * *", zone = ZONE)
    public void run() {
        var zone = ZoneId.of(ZONE);
        var today = LocalDate.now(zone);
        var date = today.minusDays(1);
        for (var account : facts.read(date, zone)) {
            try {
                if (account.recipients().isEmpty()) {
                    LOG.warn("No report recipients for account {} on {}", account.id(), date);
                    continue;
                }
                outbox.enqueue(account, date, renderer.render(account.counts()));
            } catch (RuntimeException failure) {
                LOG.error("Daily report failed for account {} on {}", account.id(), date, failure);
            }
        }
    }
}
