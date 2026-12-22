package com.fleetpulse.assistant.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.assistant.adapters.out.memory.InMemoryConversationMemoryAdapter;
import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.usecase.AskAssistantUseCase;
import com.fleetpulse.assistant.application.usecase.SearchKnowledgeUseCase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
class ClosedAlertPostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg16").asCompatibleSubstituteFor("postgres"));

    @Test
    void retriesSurviveCleanupAndPrivateChunksStayIsolated() throws Exception {
        var ds = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = JdbcClient.create(ds);
        try (var connection = ds.getConnection(); var statement = connection.createStatement()) {
            statement.execute(Files.readString(Path.of("../../../../infra/db/postgres/schema.sql")));
            statement.execute(Files.readString(Path.of("../../../../infra/db/postgres/upgrade-ftw-82.sql")));
        }
        var queue = new JdbcClosedAlertQueue(jdbc, new TransactionTemplate(new DataSourceTransactionManager(ds)));
        var embeddings = new EmbeddingPort() {
            public boolean isAvailable() { return true; }
            public float[] embed(String text) {
                float[] vector = new float[1536];
                vector[0] = 1;
                return vector;
            }
        };
        for (String subject : new String[]{"alice", "bob"}) {
            UUID account = UUID.randomUUID();
            jdbc.sql("INSERT INTO account (id,name,plan,status) VALUES (?,?,'BUSINESS','ACTIVE')")
                    .params(account, subject).update();
            jdbc.sql("""
                    INSERT INTO user_profile(account_id,keycloak_id,role,name,email)
                    VALUES (?,?,'ACCOUNT_ADMIN',?,?)
                    """).params(account, subject, subject, subject).update();
            jdbc.sql("""
                    INSERT INTO outbox_event(type, account_id, data) VALUES ('AlertClosed', ?,
                    '{"plate":"PBA-123","type":"OVER_SPEED","startedAt":"10:00","closedAt":"10:15"}')
                    """).param(account).update();
            queue.collectOne();
            queue.collectOne();
            assertThat(queue.indexOne(text -> { throw new IllegalStateException(); })).isTrue();
            assertThat(queue.indexOne(embeddings::embed)).isFalse();
            jdbc.sql("DELETE FROM outbox_event").update();
            if (subject.equals("alice")) {
                jdbc.sql("UPDATE event_embedding SET next_attempt_at = now()").update();
                assertThat(queue.indexOne(text -> {
                    var replica = CompletableFuture.supplyAsync(() -> queue.indexOne(embeddings::embed));
                    assertThat(replica.orTimeout(5, TimeUnit.SECONDS).join()).isFalse();
                    return embeddings.embed(text);
                })).isTrue();
            } else {
                for (int i = 1; i < 8; i++) {
                    jdbc.sql("UPDATE event_embedding SET next_attempt_at = now()").update();
                    assertThat(queue.indexOne(text -> { throw new IllegalStateException(); })).isTrue();
                }
            }
        }
        assertThat(jdbc.sql("SELECT attempts FROM event_embedding WHERE failed_at IS NOT NULL")
                .query(Integer.class).single()).isEqualTo(8);
        jdbc.sql("UPDATE event_embedding SET next_attempt_at = now()").update();
        assertThat(queue.indexOne(embeddings::embed)).isFalse();
        var search = new SearchKnowledgeUseCase(embeddings, new JdbcKnowledgeAdapter(jdbc), 0.5, 5);
        assertThat(search.execute("alice", "speed")).singleElement().satisfies(
                result -> assertThat(result.text()).contains("PBA-123"));
        assertThat(search.execute("bob", "speed")).isEmpty();
        var chat = new AskAssistantUseCase(messages -> messages.getFirst().text(),
                new InMemoryConversationMemoryAdapter(2, 2), embeddings, search);
        assertThat(chat.execute("alice", "speed", "shared").answer()).contains("PBA-123");
        var answer = chat.execute("bob", "speed", "shared");
        assertThat(answer.sources()).isEmpty();
        assertThat(answer.answer()).doesNotContain("PBA-123");
    }
}
