package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.adapters.out.webhook.N8nWebhookClient;
import com.fleetpulse.coreapi.application.port.out.OutboxPort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

/** Sends the pending rows of outbox_event to n8n (ADR-032). SKIP LOCKED keeps two replicas off the same row. */
@Repository
public class JdbcOutboxPublisher implements OutboxPort {
    private static final Logger log = LoggerFactory.getLogger(JdbcOutboxPublisher.class);
    private static final int MAX_ATTEMPTS = 8;

    private final JdbcClient jdbc;
    private final N8nWebhookClient webhook;

    public JdbcOutboxPublisher(JdbcClient jdbc, N8nWebhookClient webhook) {
        this.jdbc = jdbc;
        this.webhook = webhook;
    }

    /** One event per transaction: a slow or failed event does not undo the ones already sent. */
    @Override
    @Transactional
    public boolean publishNext() {
        return webhook.enabled() && jdbc.sql("""
                SELECT id, jsonb_build_object('id', id, 'type', type, 'occurredAt', occurred_at,
                                              'accountId', account_id, 'data', data)::text AS payload
                FROM outbox_event
                WHERE sent_at IS NULL AND failed_at IS NULL AND next_attempt_at <= NOW()
                ORDER BY occurred_at, id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """)
                .query((rs, row) -> new PendingEvent(rs.getObject("id", UUID.class), rs.getString("payload")))
                .optional().filter(this::deliver).isPresent();
    }

    private boolean deliver(PendingEvent event) {
        try {
            webhook.send(event.payload());
            jdbc.sql("UPDATE outbox_event SET sent_at = NOW() WHERE id = :id").param("id", event.id()).update();
            return true;
        } catch (RestClientException failure) {
            recordFailure(event.id(), failure);
            return false;
        }
    }

    @Override
    @Transactional
    public int deleteSentBefore(Instant cutoff) {
        return jdbc.sql("DELETE FROM outbox_event WHERE sent_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff)).update();
    }

    /** Waits 1, 2, 4... minutes: the 8 attempts cover about two hours without n8n. */
    private void recordFailure(UUID id, RestClientException failure) {
        int attempts = jdbc.sql("""
                UPDATE outbox_event
                SET attempts = attempts + 1,
                    next_attempt_at = NOW() + INTERVAL '1 minute' * POWER(2, attempts),
                    failed_at = CASE WHEN attempts + 1 >= :max THEN NOW() END
                WHERE id = :id
                RETURNING attempts
                """).param("max", MAX_ATTEMPTS).param("id", id).query(Integer.class).single();
        log.warn("Event not delivered id={} attempt={} cause={}", id, attempts, failure.getClass().getSimpleName());
        if (attempts >= MAX_ATTEMPTS) log.error("Event given up id={}", id);
    }

    private record PendingEvent(UUID id, String payload) { }
}
