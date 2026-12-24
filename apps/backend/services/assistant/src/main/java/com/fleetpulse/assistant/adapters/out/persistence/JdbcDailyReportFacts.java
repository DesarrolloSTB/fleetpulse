package com.fleetpulse.assistant.adapters.out.persistence;

import com.fleetpulse.assistant.application.port.out.DailyReportFacts;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDailyReportFacts implements DailyReportFacts {
    private final JdbcClient jdbc;

    public JdbcDailyReportFacts(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Account> read(LocalDate date, ZoneId zone) {
        var start = date.atStartOfDay(zone).toOffsetDateTime();
        var end = date.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
        return jdbc.sql("""
                WITH events AS (
                    SELECT vehicle_id, type FROM alert
                    WHERE type <> 'SOS' AND started_at >= :start AND started_at < :end
                    UNION ALL
                    SELECT vehicle_id, 'SOS' FROM sos_event WHERE raised_at >= :start AND raised_at < :end
                ), counts AS (
                    SELECT v.account_id, e.type, count(*) AS total
                    FROM events e JOIN vehicle v ON v.id = e.vehicle_id GROUP BY v.account_id, e.type
                )
                SELECT a.id, ARRAY(SELECT DISTINCT email FROM user_profile
                                   WHERE account_id = a.id AND role = 'ACCOUNT_ADMIN' ORDER BY email) AS emails,
                       ARRAY(SELECT type FROM counts WHERE account_id = a.id ORDER BY type) AS types,
                       ARRAY(SELECT total FROM counts WHERE account_id = a.id ORDER BY type) AS totals
                FROM account a WHERE plan = 'BUSINESS' AND status IN ('ACTIVE','GRACE')
                  AND a.created_at < :end
                  AND NOT EXISTS (SELECT 1 FROM daily_report_claim c
                                  WHERE c.account_id = a.id AND c.report_date = :date)
                """).param("start", start).param("end", end).param("date", date).query((rs, row) -> {
                    var types = (String[]) rs.getArray("types").getArray();
                    var totals = (Long[]) rs.getArray("totals").getArray();
                    var counts = new TreeMap<String, Long>();
                    for (int i = 0; i < types.length; i++) {
                        counts.put(types[i], totals[i]);
                    }
                    return new Account(rs.getObject("id", UUID.class),
                            Arrays.asList((String[]) rs.getArray("emails").getArray()), counts);
                }).list();
    }
}
