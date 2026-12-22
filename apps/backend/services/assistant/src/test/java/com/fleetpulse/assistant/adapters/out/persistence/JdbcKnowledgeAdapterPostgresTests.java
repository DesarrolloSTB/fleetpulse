package com.fleetpulse.assistant.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.usecase.IndexKnowledgeUseCase;
import com.fleetpulse.assistant.application.usecase.MarkdownChunker;
import com.fleetpulse.assistant.application.usecase.SearchKnowledgeUseCase;
import com.fleetpulse.assistant.domain.assistant.KnowledgeDocument;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
class JdbcKnowledgeAdapterPostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg16").asCompatibleSubstituteFor("postgres"));
    private static final UUID ACCOUNT_A = UUID.randomUUID();
    private static final UUID ACCOUNT_B = UUID.randomUUID();
    private static DriverManagerDataSource dataSource;
    private static JdbcClient jdbc;
    private JdbcKnowledgeAdapter knowledge;
    private final AtomicInteger embeddingCalls = new AtomicInteger();
    private final EmbeddingPort embeddings = new EmbeddingPort() {
        @Override public boolean isAvailable() { return true; }
        @Override public float[] embed(String text) {
            embeddingCalls.incrementAndGet();
            float[] vector = new float[1536];
            vector[0] = 1;
            return vector;
        }
    };

    @BeforeAll
    static void connect() {
        dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = JdbcClient.create(dataSource);
        jdbc.sql("CREATE EXTENSION vector").update();
        jdbc.sql("CREATE TABLE account (id UUID PRIMARY KEY)").update();
        jdbc.sql("CREATE TABLE user_profile (keycloak_id VARCHAR(128), account_id UUID NOT NULL)").update();
        jdbc.sql("""
                CREATE TABLE knowledge_chunk (
                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                    account_id UUID REFERENCES account(id),
                    source VARCHAR(255) NOT NULL,
                    text TEXT NOT NULL,
                    embedding VECTOR(1536) NOT NULL
                )
                """).update();
        jdbc.sql("CREATE UNIQUE INDEX ON knowledge_chunk (source) WHERE account_id IS NULL").update();
    }

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM knowledge_chunk").update();
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();
        jdbc.sql("INSERT INTO account (id) VALUES (:id)").param("id", ACCOUNT_A).update();
        jdbc.sql("INSERT INTO account (id) VALUES (:id)").param("id", ACCOUNT_B).update();
        jdbc.sql("INSERT INTO user_profile (keycloak_id, account_id) VALUES ('admin-a', :id)")
                .param("id", ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile (keycloak_id, account_id) VALUES ('admin-b', :id)")
                .param("id", ACCOUNT_B).update();
        knowledge = new JdbcKnowledgeAdapter(jdbc);
        embeddingCalls.set(0);
    }

    @Test
    void sharedContentIsVisibleToBothAccountsButPrivateContentStaysIsolated() {
        List<KnowledgeDocument> docs = new MarkdownChunker().chunk("shared.md", "# Shared\nShared help.");
        IndexKnowledgeUseCase indexer = new IndexKnowledgeUseCase(embeddings, knowledge);
        indexer.execute(docs);
        indexer.execute(docs);
        assertThat(embeddingCalls.get()).isEqualTo(1);
        jdbc.sql("""
                INSERT INTO knowledge_chunk (account_id, source, text, embedding)
                VALUES (:accountId, 'knowledge/shared.md#shared', 'B only', CAST(:vector AS vector))
                """)
                .param("accountId", ACCOUNT_B)
                .param("vector", vectorLiteral(vector()))
                .update();

        SearchKnowledgeUseCase search = new SearchKnowledgeUseCase(embeddings, knowledge, 0.9, 5);
        var accountA = search.execute("admin-a", "Shared help", 5);
        var accountB = search.execute("admin-b", "Shared help", 5);

        assertThat(accountA).extracting(result -> result.source()).containsExactly("knowledge/shared.md#shared");
        assertThat(accountA).extracting(result -> result.text()).doesNotContain("B only");
        assertThat(accountB).extracting(result -> result.text()).contains("# Shared\nShared help.", "B only");
        // The private text has the same source: indexing again must not touch it.
        indexer.execute(docs);
        assertThat(search.execute("no-account", "Shared help", 5)).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM knowledge_chunk WHERE source = 'knowledge/shared.md#shared' AND account_id IS NULL")
                .query(Integer.class).single()).isEqualTo(1);
        assertThat(embeddingCalls.get()).isEqualTo(3);
    }

    @Test
    void onlyOneReplicaIndexesAtATime() {
        PostgresIndexLockAdapter lock = new PostgresIndexLockAdapter(dataSource);
        AtomicInteger runs = new AtomicInteger();

        lock.runIfAvailable(() -> {
            runs.incrementAndGet();
            lock.runIfAvailable(runs::incrementAndGet);
        });
        lock.runIfAvailable(runs::incrementAndGet);

        assertThat(runs.get()).isEqualTo(2);
    }

    private static float[] vector() {
        float[] vector = new float[1536];
        vector[0] = 1;
        return vector;
    }

    private static String vectorLiteral(float[] values) {
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) text.append(',');
            text.append(values[i]);
        }
        return text.append(']').toString();
    }
}
