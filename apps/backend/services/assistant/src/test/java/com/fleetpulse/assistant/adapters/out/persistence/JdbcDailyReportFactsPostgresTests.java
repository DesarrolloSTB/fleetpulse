package com.fleetpulse.assistant.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.assistant.application.port.out.DailyReportFacts.Account;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdbcDailyReportFactsPostgresTests extends DailyReportDatabase {
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 22);

    @BeforeEach
    void clean() {
        jdbc.sql("TRUNCATE account CASCADE").update();
    }

    @Test
    void separatesTenantsAdminsAndLocalDayBoundaries() {
        UUID first = account("BUSINESS", "ACTIVE");
        UUID second = account("BUSINESS", "GRACE");
        UUID empty = account("BUSINESS", "ACTIVE");
        account("FLEET", "ACTIVE");
        account("BUSINESS", "READ_ONLY");
        for (String email : new String[]{"a@example.org", "b@example.org", "driver@example.org"}) {
            jdbc.sql("INSERT INTO user_profile(account_id,keycloak_id,role,name,email) VALUES (?,?,?,?,?)")
                    .params(first, email, email.startsWith("driver") ? "DRIVER" : "ACCOUNT_ADMIN", "User", email).update();
        }
        var start = OffsetDateTime.parse("2026-12-22T00:00:00-05:00");
        var end = start.plusDays(1);
        UUID vehicle = vehicle(first);
        alert(vehicle, "NO_SIGNAL", start.minusSeconds(1));
        alert(vehicle, "NO_SIGNAL", start);
        alert(vehicle, "NO_SIGNAL", end);
        UUID linked = alert(vehicle, "SOS", start);
        for (var time : new OffsetDateTime[]{start, end}) {
            jdbc.sql("INSERT INTO sos_event(vehicle_id,alert_id,source,raised_at) VALUES (?,?,'APP',?)")
                    .params(vehicle, linked, time).update();
        }
        alert(vehicle(second), "OVER_SPEED", end.minusSeconds(1));
        var results = new JdbcDailyReportFacts(jdbc).read(DATE, ZONE);
        assertThat(results).containsExactlyInAnyOrder(
                new Account(first, List.of("a@example.org", "b@example.org"), Map.of("NO_SIGNAL", 1L, "SOS", 1L)),
                new Account(second, List.of(), Map.of("OVER_SPEED", 1L)), new Account(empty, List.of(), Map.of()));
    }

    @Test
    void skipsClaimedAccountsAndAccountsCreatedAfterTheDay() {
        UUID claimed = account("BUSINESS", "ACTIVE");
        UUID future =
                account("BUSINESS", "ACTIVE", OffsetDateTime.parse("2026-12-23T00:00:00-05:00"));
        jdbc.sql("INSERT INTO daily_report_claim(account_id, report_date) VALUES (?,?)")
                .params(claimed, DATE).update();
        var results = new JdbcDailyReportFacts(jdbc).read(DATE, ZONE);
        assertThat(results).extracting(Account::id).doesNotContain(claimed, future);
    }

    private UUID account(String plan, String status) {
        return account(plan, status, OffsetDateTime.parse("2026-12-01T00:00:00-05:00"));
    }

    private UUID account(String plan, String status, OffsetDateTime createdAt) {
        return jdbc.sql("INSERT INTO account(name,plan,status,created_at) VALUES ('Fleet',?,?,?) RETURNING id")
                .params(plan, status, createdAt).query(UUID.class).single();
    }

    private UUID vehicle(UUID account) {
        return jdbc.sql("""
                INSERT INTO vehicle(account_id,plate,type,model,engine_state,doors_state)
                VALUES (?,'ABC','CAR','Car','OFF','LOCKED') RETURNING id
                """).param(account).query(UUID.class).single();
    }

    private UUID alert(UUID vehicle, String type, OffsetDateTime time) {
        return jdbc.sql("INSERT INTO alert(vehicle_id,type,started_at,closed_at) VALUES (?,?,?,?) RETURNING id")
                .params(vehicle, type, time, time).query(UUID.class).single();
    }
}
