package com.fleetpulse.assistant.adapters.out.persistence;

import com.fleetpulse.assistant.application.port.out.ClosedAlertQueue;
import com.fleetpulse.assistant.domain.assistant.ClosedAlert;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

@Repository
public class JdbcClosedAlertQueue implements ClosedAlertQueue {
    private static final Logger LOG = LoggerFactory.getLogger(JdbcClosedAlertQueue.class);
    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;

    public JdbcClosedAlertQueue(JdbcClient jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    @Override
    public void collectOne() {
        jdbc.sql("""
                INSERT INTO event_embedding (event_id, account_id, data)
                SELECT id, account_id, data FROM outbox_event o
                WHERE type = 'AlertClosed'
                  AND NOT EXISTS (SELECT 1 FROM event_embedding e WHERE e.event_id = o.id)
                ORDER BY occurred_at, id LIMIT 1
                ON CONFLICT (event_id) DO NOTHING
                """).update();
    }

    @Override
    public boolean indexOne(Function<String, float[]> embed) {
        return Boolean.TRUE.equals(transactions.execute(tx -> {
            var next = jdbc.sql("""
                    SELECT event_id, account_id, data->>'plate', data->>'type', data->>'value',
                           data->>'startedAt', data->>'closedAt', data->>'place'
                    FROM event_embedding
                    WHERE done_at IS NULL AND failed_at IS NULL AND next_attempt_at <= now()
                    ORDER BY next_attempt_at, event_id LIMIT 1 FOR UPDATE SKIP LOCKED
                    """).query((row, n) -> new ClosedAlert(row.getObject(1, UUID.class),
                            row.getObject(2, UUID.class), row.getString(3), row.getString(4),
                            row.getString(5), row.getString(6), row.getString(7), row.getString(8))).optional();
            if (next.isEmpty()) {
                return false;
            }
            ClosedAlert alert = next.get();
            Object savepoint = tx.createSavepoint();
            try {
                String text = alert.text();
                float[] vector = embed.apply(text);
                jdbc.sql("""
                        INSERT INTO knowledge_chunk (id, account_id, source, text, embedding)
                        VALUES (?, ?, ?, ?, CAST(? AS vector))
                        """).params(alert.eventId(), alert.accountId(), "alert:" + alert.eventId(),
                                text, Arrays.toString(vector)).update();
                jdbc.sql("UPDATE event_embedding SET done_at = now(), data = NULL WHERE event_id = ?")
                        .param(alert.eventId()).update();
            } catch (RuntimeException failure) {
                tx.rollbackToSavepoint(savepoint);
                LOG.warn("Alert event {} was not indexed: {}", alert.eventId(), failure.getClass().getSimpleName());
                jdbc.sql("""
                        UPDATE event_embedding SET attempts = attempts + 1,
                            next_attempt_at = now() + interval '1 minute' * (1 << attempts),
                            failed_at = CASE WHEN attempts + 1 >= 8 THEN now() END
                        WHERE event_id = ?
                        """).param(alert.eventId()).update();
            }
            tx.releaseSavepoint(savepoint);
            return true;
        }));
    }
}
