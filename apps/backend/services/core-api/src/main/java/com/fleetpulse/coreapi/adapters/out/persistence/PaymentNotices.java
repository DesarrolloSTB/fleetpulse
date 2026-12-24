package com.fleetpulse.coreapi.adapters.out.persistence;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Outbox events about payments, saved in the transaction of the payment. n8n sends the emails (ADR-032). */
record PaymentNotices(JdbcClient jdbc) {

    /** One event for the team of FleetPulse and one for the main admin (FTW-74). n8n sends both emails. */
    void orderInstallation(UUID accountId, int devices) {
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                SELECT event.type, a.id, event.data || jsonb_build_object('devices', CAST(:devices AS int),
                    'account', a.name, 'name', p.name, 'phone', a.contact_phone, 'city', a.city)
                FROM account a JOIN user_profile p ON p.account_id = a.id AND p.is_main_admin
                CROSS JOIN LATERAL (VALUES
                    ('GpsOrdered', CAST('{}' AS jsonb)),
                    ('GpsOrderReceived', jsonb_build_object('recipients', jsonb_build_array(p.email)))
                ) AS event (type, data)
                WHERE a.id = :accountId
                """).param("devices", devices).param("accountId", accountId).update();
    }

    /** The main admin has until the end of the grace period to pay (FTW-84). */
    void warnFailedPayment(UUID accountId) {
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                SELECT 'MonthlyPaymentFailed', a.id, jsonb_build_object('account', a.name, 'name', p.name,
                    'graceUntil', a.grace_until, 'recipients', jsonb_build_array(p.email))
                FROM account a JOIN user_profile p ON p.account_id = a.id AND p.is_main_admin
                WHERE a.id = :accountId
                """).param("accountId", accountId).update();
    }
}
