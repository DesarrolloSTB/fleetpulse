package com.fleetpulse.assistant.adapters.out.persistence;

import com.fleetpulse.assistant.application.port.out.DailyReportFacts.Account;
import com.fleetpulse.assistant.application.port.out.DailyReportOutbox;
import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDailyReportOutbox implements DailyReportOutbox {
    private final JdbcClient jdbc;

    public JdbcDailyReportOutbox(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void enqueue(Account account, LocalDate date, String text) {
        jdbc.sql("""
                WITH claim AS (
                    INSERT INTO daily_report_claim(account_id, report_date) VALUES (:id, :date)
                    ON CONFLICT DO NOTHING RETURNING account_id, report_date
                )
                INSERT INTO outbox_event(type, account_id, data)
                SELECT 'DailyReportReady', account_id, jsonb_build_object('reportDate', report_date,
                    'recipients', CAST(:emails AS text[]), 'subject', CAST(:subject AS text),
                    'text', CAST(:text AS text)) FROM claim
                """).param("id", account.id()).param("date", date)
                .param("emails", new SqlArrayValue("text", account.recipients().toArray()))
                .param("subject", "FleetPulse daily report - " + date).param("text", text).update();
    }
}
