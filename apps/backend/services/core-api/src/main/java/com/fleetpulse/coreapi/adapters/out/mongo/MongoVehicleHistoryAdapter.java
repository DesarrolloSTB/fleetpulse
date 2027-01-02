package com.fleetpulse.coreapi.adapters.out.mongo;

import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import com.mongodb.client.FindIterable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

@Repository
class MongoVehicleHistoryAdapter implements VehicleHistoryPort {
    private final MongoTemplate mongo;

    MongoVehicleHistoryAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public List<HistoryPoint> read(UUID account, UUID vehicle, Instant from, Instant to, Instant now, int limit) {
        return query(account, vehicle, from, to, now, limit).map(MongoVehicleHistoryAdapter::toPoint)
                .into(new ArrayList<>());
    }

    @Override
    public void stream(UUID account, UUID vehicle, Instant from, Instant to, Instant now, Consumer<HistoryPoint> consumer) {
        try (var cursor = query(account, vehicle, from, to, now, 0).iterator()) {
            while (cursor.hasNext()) {
                consumer.accept(toPoint(cursor.next()));
            }
        }
    }

    private static HistoryPoint toPoint(Document row) {
        var coords = row.get("location", Document.class).getList("coordinates", Number.class);
        return new HistoryPoint(BigDecimal.valueOf(coords.get(1).doubleValue()),
                BigDecimal.valueOf(coords.get(0).doubleValue()), row.getDate("time").toInstant(),
                number(row, "speed"), number(row, "heading"), row.getBoolean("ignition"));
    }

    FindIterable<Document> query(UUID account, UUID vehicle, Instant from, Instant to, Instant now, int limit) {
        var filter = new Document("accountId", account.toString()).append("vehicleId", vehicle.toString())
                .append("time", new Document("$gte", Date.from(from)).append("$lt", Date.from(to)))
                .append("expiresAt", new Document("$gt", Date.from(now)));
        return mongo.getCollection("positions").find(filter)
                .projection(new Document("_id", 0).append("location.coordinates", 1).append("time", 1)
                        .append("speed", 1).append("heading", 1).append("ignition", 1))
                .sort(new Document("time", 1)).limit(limit);
    }

    private static @Nullable BigDecimal number(Document row, String key) {
        Number value = row.get(key, Number.class);
        return value == null ? null : BigDecimal.valueOf(value.doubleValue());
    }
}
