package com.fleetpulse.assistant.adapters.out.persistence;

import com.fleetpulse.assistant.application.port.out.KnowledgePort;
import com.fleetpulse.assistant.domain.assistant.KnowledgeDocument;
import com.fleetpulse.assistant.domain.assistant.KnowledgeResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeAdapter implements KnowledgePort {
    private final JdbcClient jdbc;

    public JdbcKnowledgeAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UUID> accountForSubject(String subject) {
        return jdbc.sql("SELECT account_id FROM user_profile WHERE keycloak_id = :subject")
                .param("subject", subject)
                .query(UUID.class)
                .optional();
    }

    @Override
    public Optional<String> textForSource(String source) {
        return jdbc.sql("SELECT text FROM knowledge_chunk WHERE source = :source AND account_id IS NULL")
                .param("source", source)
                .query(String.class)
                .optional();
    }

    @Override
    public void save(KnowledgeDocument document, float[] embedding) {
        jdbc.sql("""
                INSERT INTO knowledge_chunk (account_id, source, text, embedding)
                VALUES (NULL, :source, :text, CAST(:embedding AS vector))
                ON CONFLICT (source) WHERE account_id IS NULL DO UPDATE SET text = EXCLUDED.text, embedding = EXCLUDED.embedding
                """)
                .param("source", document.source())
                .param("text", document.text())
                .param("embedding", vectorLiteral(embedding))
                .update();
    }

    @Override
    public List<KnowledgeResult> search(UUID accountId, float[] embedding, int limit, double minimumScore) {
        String vector = vectorLiteral(embedding);
        return jdbc.sql("""
                SELECT source, text, 1 - (embedding <=> CAST(:vector AS vector)) AS score
                FROM knowledge_chunk
                WHERE (account_id = :accountId OR account_id IS NULL)
                  AND 1 - (embedding <=> CAST(:vector AS vector)) >= :minimumScore
                ORDER BY embedding <=> CAST(:vector AS vector)
                LIMIT :limit
                """)
                .param("vector", vector)
                .param("accountId", accountId)
                .param("minimumScore", minimumScore)
                .param("limit", limit)
                .query((row, number) -> new KnowledgeResult(
                        row.getString("source"), row.getString("text"), row.getDouble("score")))
                .list();
    }

    private static String vectorLiteral(float[] values) {
        StringBuilder vector = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                vector.append(',');
            }
            vector.append(values[i]);
        }
        return vector.append(']').toString();
    }
}
