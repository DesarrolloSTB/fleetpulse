package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

@Testcontainers
class DynamoAuditAdapterTests {
    @Container
    static final GenericContainer<?> DATABASE = new GenericContainer<>("amazon/dynamodb-local:2.6.1")
            .withExposedPorts(8000);

    @Test
    void refusesDuplicatesAndReturnsOnlyTheLatestFiftyAccountEvents() {
        URI endpoint = URI.create("http://" + DATABASE.getHost() + ":" + DATABASE.getMappedPort(8000));
        try (var client = DynamoDbClient.builder().endpointOverride(endpoint).region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")))
                .build()) {
            String table = "command_audit";
            client.createTable(r -> r.tableName(table).billingMode(BillingMode.PAY_PER_REQUEST)
                    .attributeDefinitions(List.of("PK", "SK", "GSI1PK", "GSI1SK").stream()
                            .map(k -> AttributeDefinition.builder().attributeName(k)
                                    .attributeType(ScalarAttributeType.S).build()).toList())
                    .keySchema(keys("PK", "SK"))
                    .globalSecondaryIndexes(i -> i.indexName("GSI1").keySchema(keys("GSI1PK", "GSI1SK"))
                            .projection(p -> p.projectionType(ProjectionType.ALL))));
            var store = new DynamoAuditAdapter(client, table);
            UUID account = UUID.randomUUID();
            List<AuditEvent> expected = new ArrayList<>();
            for (int i = 0; i < 51; i++) {
                var event = new AuditEvent(UUID.randomUUID(), account, "actor", AuditEvent.Action.USER_UPDATED,
                        "USER", UUID.randomUUID(), Instant.EPOCH.plusNanos(i));
                store.append(event);
                expected.add(event);
            }
            store.append(AuditEvent.of(UUID.randomUUID(), "actor", AuditEvent.Action.USER_DELETED, UUID.randomUUID()));
            assertThatThrownBy(() -> store.append(expected.getFirst()))
                    .isInstanceOf(ConditionalCheckFailedException.class);
            Collections.reverse(expected);
            assertThat(store.listByAccount(account)).containsExactlyElementsOf(expected.subList(0, 50));
        }
    }

    private static List<KeySchemaElement> keys(String hash, String range) {
        return List.of(KeySchemaElement.builder().attributeName(hash).keyType(KeyType.HASH).build(),
                KeySchemaElement.builder().attributeName(range).keyType(KeyType.RANGE).build());
    }
}
