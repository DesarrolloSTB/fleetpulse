package com.fleetpulse.coreapi.adapters.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.mongodb.client.MongoClients;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.MountableFile;

@Testcontainers(disabledWithoutDocker = true)
class MongoVehicleHistoryAdapterTests {
    private static final Path INIT = Path.of(System.getProperty("fleetpulse.schema-sql",
            "../../../../infra/db/postgres/schema.sql")).resolveSibling("../mongo/10-init-mongo.js").normalize();
    @Container
    static final MongoDBContainer MONGO = FleetPulseContainers.mongo()
            .withCopyFileToContainer(MountableFile.forHostPath(INIT), "/init.js");
    private final UUID account = UUID.randomUUID(), vehicle = UUID.randomUUID();
    private final Instant from = Instant.parse("2020-12-20T05:00:00Z");
    private final Instant expiry = Instant.parse("2100-01-01T00:00:00Z");

    @Test
    void readsOnlyMatchingPointsInTimeOrderWithAnIndex() throws Exception {
        assertThat(MONGO.execInContainer("mongosh", "--quiet", "--eval",
                "db.adminCommand({setParameter: 1, ttlMonitorEnabled: false})").getExitCode()).isZero();
        assertThat(MONGO.execInContainer("mongosh", "--quiet", "--file", "/init.js").getExitCode()).isZero();
        try (var client = MongoClients.create(MONGO.getConnectionString())) {
            var mongo = new MongoTemplate(client, "fleetpulse");
            var adapter = new MongoVehicleHistoryAdapter(mongo);
            var rows = mongo.getCollection("positions");
            Instant now = from.plusSeconds(86400);
            Instant to = from.plusMillis(5);
            rows.insertMany(List.of(point(account, vehicle, 4).append("speed", 3).append("heading", 90.5).append("ignition", true),
                    point(account, vehicle, 0), point(account, vehicle, -1), point(account, vehicle, 5),
                    point(UUID.randomUUID(), vehicle, 1), point(account, UUID.randomUUID(), 2),
                    point(account, vehicle, 3).append("expiresAt", Date.from(now))));
            var points = adapter.read(account, vehicle, from, to, now, 10001);
            assertThat(points).hasSize(2);
            var first = points.getFirst();
            assertThat(first.lat()).isEqualByComparingTo("-1.5");
            assertThat(first.lon()).isEqualByComparingTo("-78");
            assertThat(first.recordedAt()).isEqualTo(from);
            assertThat(first.speed()).isNull();
            assertThat(first.heading()).isNull();
            assertThat(first.ignition()).isNull();
            assertThat(points.getLast().ignition()).isTrue();
            assertThat(points.getLast().recordedAt()).isEqualTo(from.plusMillis(4));
            assertThat(points.getLast().speed()).isEqualByComparingTo("3");
            assertThat(points.getLast().heading()).isEqualByComparingTo("90.5");
            var plan = adapter.query(account, vehicle, from, to, now, 10001).explain()
                    .get("queryPlanner", Document.class).get("winningPlan", Document.class).toJson();
            assertThat(plan).contains("IXSCAN").doesNotContain("COLLSCAN");
            var dense = new ArrayList<Document>();
            for (int i = 10; i < 10050; i++) dense.add(point(account, vehicle, i));
            rows.insertMany(dense);
            assertThat(adapter.read(account, vehicle, from.plusMillis(10), now, now, 10001)).hasSize(10001);

            var streamed = new java.util.concurrent.atomic.AtomicInteger();
            adapter.stream(account, vehicle, from.plusMillis(10), now, now, ignored -> streamed.incrementAndGet());
            assertThat(streamed.get()).isEqualTo(10040);
        }
    }

    private Document point(UUID tenant, UUID id, int millis) {
        return new Document("accountId", tenant.toString()).append("vehicleId", id.toString())
                .append("imei", "111").append("source", "PHONE").append("time", Date.from(from.plusMillis(millis)))
                .append("expiresAt", Date.from(expiry)).append("location",
                        new Document("type", "Point").append("coordinates", List.of(-78, -1.5)));
    }
}
