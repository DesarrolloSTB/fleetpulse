package com.fleetpulse.gpsgateway.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.fleetpulse.gpsgateway.adapters.out.persistence.JdbcDeviceDirectoryTests;
import com.fleetpulse.gpsgateway.application.port.out.FindMovementPort;
import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishStatusPort;
import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** Verifies OsmAnd handling against real PostgreSQL, where null bytes fail JDBC queries if unvalidated. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MockitoBean(types = {FindMovementPort.class, PublishPositionPort.class, PublishStatusPort.class,
        SavePositionPort.class, RecordStopPort.class})
class OsmandPostgresTests {
    private static final String REGISTERED_IMEI = JdbcDeviceDirectoryTests.IMEI;

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg16").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of(System.getProperty("fleetpulse.schema-sql"))),
                    "/docker-entrypoint-initdb.d/10-schema.sql");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        POSTGRES.start();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient jdbc;

    @MockitoBean
    private GpsTracePort traces;

    private final HttpClient http = HttpClient.newHttpClient();
    private final String now = String.valueOf(Instant.now().getEpochSecond());

    @BeforeAll
    void seedDatabase() {
        jdbc.sql("TRUNCATE account CASCADE").update();
        UUID accountId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status) VALUES (?, 'Acme Fleet', 'FLEET', 'ACTIVE')")
                .param(accountId).update();
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, plate, type, model, engine_state, doors_state)
                VALUES (?, ?, 'ABC-1234', 'TRUCK', 'Model', 'OFF', 'LOCKED')
                """).params(vehicleId, accountId).update();
        jdbc.sql("""
                INSERT INTO gps_device (id, vehicle_id, imei, type, installation_status)
                VALUES (?, ?, ?, 'OSMAND', 'INSTALLED')
                """).params(UUID.randomUUID(), vehicleId, REGISTERED_IMEI).update();
    }

    @BeforeEach
    void stubTraces() {
        when(traces.find(any())).thenReturn(GpsTrace.NOTHING);
    }

    @Test
    void osmandNullByteInIdIsBadRequestOnPostgres() throws Exception {
        String url = "http://localhost:" + port + OsmandController.PATH
                + "?id=%27%22%00%3CscrIpt%3Etest&lat=-0.22&lon=-78.49&timestamp=" + now;
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"INVALID_POSITION\"");
        assertThat(response.body()).doesNotContain("scrIpt");
    }

    @Test
    void unknownFifteenDigitImeiIsNotFoundOnPostgres() throws Exception {
        String url = "http://localhost:" + port + OsmandController.PATH
                + "?id=000000000000000&lat=-0.22&lon=-78.49&timestamp=" + now;
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"DEVICE_NOT_FOUND\"");
    }

    @Test
    void registeredDeviceIsAcceptedOnPostgres() throws Exception {
        String url = "http://localhost:" + port + OsmandController.PATH
                + "?id=" + REGISTERED_IMEI + "&lat=-0.22&lon=-78.49&timestamp=" + now;
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @Test
    void trackerPathWithNullByteReturns400() throws Exception {
        String url = "http://localhost:" + port + "/api/v1/tracker/123%00456/positions";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "[{\"lat\":-0.22,\"lon\":-78.49,\"recordedAt\":\"2026-12-28T15:09:44Z\"}]"))
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(400);
    }
}
