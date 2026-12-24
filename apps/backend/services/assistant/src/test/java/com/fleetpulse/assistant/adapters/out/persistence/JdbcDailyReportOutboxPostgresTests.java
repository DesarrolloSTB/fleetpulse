package com.fleetpulse.assistant.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.assistant.application.port.out.DailyReportFacts.Account;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class JdbcDailyReportOutboxPostgresTests extends DailyReportDatabase {
    @Test
    void rollsBackFailedEnqueueAndKeepsWinningClaimAfterPruning() throws Exception {
        jdbc.sql("DROP TABLE daily_report_claim").update();
        var upgrade = Files.readString(Path.of("../../../../infra/db/postgres/upgrade-ftw-118.sql"));
        jdbc.sql(upgrade).update();
        jdbc.sql(upgrade).update();
        var id = jdbc.sql("INSERT INTO account(name,plan,status) VALUES ('Fleet','BUSINESS','ACTIVE') RETURNING id")
                .query(UUID.class).single();
        var account = new Account(id, List.of("admin@example.org"), Map.of());
        var outbox = new JdbcDailyReportOutbox(jdbc);
        var date = LocalDate.of(2026, 12, 22);
        jdbc.sql("ALTER TABLE outbox_event ADD CHECK (data->>'text' <> 'fail')").update();
        assertThatThrownBy(() -> outbox.enqueue(account, date, "fail")).isInstanceOf(DataIntegrityViolationException.class);
        var start = new CyclicBarrier(2);
        Callable<Void> replica = () -> {
            start.await(5, TimeUnit.SECONDS);
            outbox.enqueue(account, date, "No events yesterday");
            return null;
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var task : pool.invokeAll(List.of(replica, replica), 10, TimeUnit.SECONDS)) {
                task.get();
            }
        }
        assertThat(jdbc.sql("""
                SELECT type = 'DailyReportReady' AND account_id = ? AND data = '{
                    "reportDate":"2026-12-22","subject":"FleetPulse daily report - 2026-12-22",
                    "recipients":["admin@example.org"],"text":"No events yesterday"}'::jsonb FROM outbox_event
                """).param(id).query(Boolean.class).single()).isTrue();
        jdbc.sql("DELETE FROM outbox_event").update();
        outbox.enqueue(account, date, "Retry");
        assertThat(jdbc.sql("SELECT count(*) FROM outbox_event").query(Integer.class).single()).isZero();
    }
}
