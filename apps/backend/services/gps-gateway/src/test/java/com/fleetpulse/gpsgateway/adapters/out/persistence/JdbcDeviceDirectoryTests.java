package com.fleetpulse.gpsgateway.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

public class JdbcDeviceDirectoryTests {
    public static final String IMEI = "356938035643809";
    public static final UUID VEHICLE = UUID.randomUUID();
    public static final UUID ACCOUNT = UUID.randomUUID();

    private EmbeddedDatabase database;
    private JdbcDeviceDirectory directory;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        seedDevice(jdbc);
        directory = new JdbcDeviceDirectory(jdbc);
    }

    /** One vehicle with one tracker, IMEI {@link #IMEI}. */
    public static void seedDevice(JdbcClient jdbc) {
        jdbc.sql("CREATE TABLE account (id UUID, plan VARCHAR)").update();
        jdbc.sql("CREATE TABLE vehicle (id UUID, account_id UUID, state VARCHAR DEFAULT 'ACTIVE')").update();
        jdbc.sql("CREATE TABLE gps_device (id UUID PRIMARY KEY, vehicle_id UUID, imei VARCHAR, type VARCHAR)").update();
        jdbc.sql("CREATE TABLE phone_tracker_link (device_id UUID PRIMARY KEY, token_digest VARBINARY)").update();
        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET')").params(ACCOUNT).update();
        jdbc.sql("INSERT INTO vehicle (id, account_id) VALUES (?, ?)").params(VEHICLE, ACCOUNT).update();
        jdbc.sql("INSERT INTO gps_device VALUES (?, ?, ?, 'PHONE')").params(UUID.randomUUID(), VEHICLE, IMEI).update();
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void findsTheVehicleAndAccountOfARegisteredImei() {
        assertThat(directory.findByImei(IMEI)).contains(new DeviceIdentity(VEHICLE, ACCOUNT, Plan.FLEET, "PHONE"));
    }

    @Test
    void linkedPhoneIsExcludedFromImeiLookupEvenAfterRevocation() {
        JdbcClient jdbc = JdbcClient.create(database);
        jdbc.sql("INSERT INTO phone_tracker_link SELECT id, ? FROM gps_device WHERE imei = ?")
                .params(new byte[32], IMEI).update();
        assertThat(directory.findByImei(IMEI)).isEmpty();

        jdbc.sql("UPDATE phone_tracker_link SET token_digest = NULL").update();
        assertThat(directory.findByImei(IMEI)).isEmpty();
    }

    @Test
    void unknownImeiIsEmpty() {
        assertThat(directory.findByImei("000000000000000")).isEmpty();
    }

    @Test
    void ignoresArchivedVehicles() {
        JdbcClient jdbc = JdbcClient.create(database);
        jdbc.sql("UPDATE vehicle SET state = 'ARCHIVED' WHERE id = ?").param(VEHICLE).update();
        assertThat(directory.findByImei(IMEI)).isEmpty();
    }
}
