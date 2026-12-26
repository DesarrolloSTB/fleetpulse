package com.fleetpulse.gpsgateway.adapters.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.position.Position;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.MountableFile;

/** The adapter against a real MongoDB with the validator and the indexes of infra/db/mongo. */
@Testcontainers(disabledWithoutDocker = true)
class MongoPositionHistoryTests {
    @Container
    private static final MongoDBContainer MONGO = new MongoDBContainer("mongo:8.0.38")
            .withCopyFileToContainer(
                    MountableFile.forHostPath(System.getProperty("fleetpulse.mongo-init")), "/init-mongo.js");
    private static final Instant TIME = Instant.parse("2026-12-15T03:35:00Z");

    private MongoClient client;
    private MongoTemplate mongo;

    @BeforeEach
    void connect() throws Exception {
        ExecResult script = MONGO.execInContainer("mongosh", "--quiet", "--file", "/init-mongo.js");
        assertThat(script.getExitCode()).as(script.getStderr()).isZero();
        client = MongoClients.create(MONGO.getConnectionString());
        mongo = new MongoTemplate(client, "fleetpulse");
    }

    @AfterEach
    void disconnect() {
        client.close();
    }

    @Test
    void savesThePositionOfAGpsDevice() {
        DeviceIdentity truck = device("GT06");

        save(truck, new Position("111", -0.18, -78.46, TIME, 36.0, 49.0, true, 13, null));

        Document saved = find(truck);
        assertThat(saved).containsEntry("accountId", truck.accountId().toString()).containsEntry("imei", "111")
                .containsEntry("time", Date.from(TIME)).containsEntry("speed", 36.0).containsEntry("heading", 49.0)
                .containsEntry("ignition", true).containsEntry("satellites", 13).containsEntry("source", "GT06")
                .containsEntry("expiresAt", Date.from(Instant.parse("2027-01-14T03:35:00Z")));
        assertThat(saved.get("location", Document.class).getList("coordinates", Double.class))
                .isEqualTo(List.of(-78.46, -0.18));
    }

    @Test
    void savesThePositionOfAPhoneWithoutIgnition() {
        DeviceIdentity phone = device("PHONE");

        save(phone, new Position("222", -0.18, -78.46, TIME, null, null, null, null, 8.5));

        assertThat(find(phone)).containsEntry("ignition", null).containsEntry("accuracy", 8.5).containsEntry("source", "PHONE");
    }

    @Test
    void savesTheSamePointOnceWhenThePhoneRetriesIt() {
        DeviceIdentity phone = device("PHONE");
        Position point = new Position("333", -0.18, -78.46, TIME, 12.0, 90.0, null);

        save(phone, point);
        save(phone, point);

        assertThat(positions(phone)).hasSize(1);
    }

    @Test
    void savesTwoDocumentsWithDifferentCaptureTimes() {
        DeviceIdentity phone = device("PHONE");

        save(phone, new Position("444", -0.18, -78.46, TIME, null, null, null));
        save(phone, new Position("444", -0.18, -78.46, TIME.plusSeconds(10), null, null, null));

        assertThat(positions(phone)).hasSize(2);
    }

    private void save(DeviceIdentity device, Position position) {
        new MongoPositionHistory(mongo).save(device, position, device.plan().expiryOf(position.recordedAt()));
    }

    private Document find(DeviceIdentity device) {
        return mongo.getCollection("positions").find(new Document("vehicleId", device.vehicleId().toString())).first();
    }

    private List<Document> positions(DeviceIdentity device) {
        return mongo.getCollection("positions")
                .find(new Document("vehicleId", device.vehicleId().toString()))
                .into(new ArrayList<>());
    }

    private static DeviceIdentity device(String type) {
        return new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID(), Plan.FLEET, type);
    }
}
