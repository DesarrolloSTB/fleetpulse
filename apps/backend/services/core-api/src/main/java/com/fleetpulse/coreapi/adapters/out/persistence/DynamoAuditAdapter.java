package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.AuditEventPort;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

@Repository
public class DynamoAuditAdapter implements AuditEventPort {
    private static final DateTimeFormatter TIME = new DateTimeFormatterBuilder().appendInstant(9).toFormatter();
    private final DynamoDbClient client;
    private final String table;

    public DynamoAuditAdapter(@Lazy DynamoDbClient client, @Value("${DYNAMODB_AUDIT_TABLE:command_audit}") String table) {
        this.client = client;
        this.table = table;
    }

    @Override
    public void append(AuditEvent event) {
        String time = TIME.format(event.at());
        var item = Map.ofEntries(
                field("PK", "EVENT#" + event.eventId()), field("SK", "EVENT"),
                field("GSI1PK", "ACCOUNT#" + event.accountId()),
                field("GSI1SK", "TS#" + time + "#" + event.eventId()),
                field("eventId", event.eventId()), field("accountId", event.accountId()),
                field("actorId", event.actorId()), field("action", event.action()),
                field("targetType", event.targetType()), field("targetId", event.targetId()), field("at", time));
        client.putItem(r -> r.tableName(table).item(item)
                .conditionExpression("attribute_not_exists(PK) AND attribute_not_exists(SK)"));
    }

    @Override
    public List<AuditEvent> listByAccount(UUID accountId) {
        var result = client.query(r -> r.tableName(table).indexName("GSI1")
                .keyConditionExpression("GSI1PK = :account")
                .expressionAttributeValues(Map.of(":account", AttributeValue.fromS("ACCOUNT#" + accountId)))
                .scanIndexForward(false).limit(50));
        return result.items().stream().map(DynamoAuditAdapter::read).toList();
    }

    private static Map.Entry<String, AttributeValue> field(String name, Object value) {
        return Map.entry(name, AttributeValue.fromS(value.toString()));
    }

    private static AuditEvent read(Map<String, AttributeValue> item) {
        return new AuditEvent(UUID.fromString(item.get("eventId").s()), UUID.fromString(item.get("accountId").s()),
                item.get("actorId").s(), AuditEvent.Action.valueOf(item.get("action").s()), item.get("targetType").s(),
                UUID.fromString(item.get("targetId").s()), Instant.parse(item.get("at").s()));
    }
}
