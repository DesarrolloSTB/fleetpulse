package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.SignupCommand;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.MonitoredVehicle;
import com.fleetpulse.coreapi.adapters.out.webhook.N8nWebhookClient;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class JdbcOutboxPublisherPostgresTests {
    private static final String SECRET = "test-webhook-secret";

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    private static JdbcClient jdbc;
    private static TransactionTemplate transactions;
    private static DriverManagerDataSource dataSource;
    private VehicleFixtures fixtures;
    private HttpServer server;

    @BeforeAll
    static void connect() {
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = JdbcClient.create(dataSource);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
        jdbc.sql("TRUNCATE outbox_event").update();
    }

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void rollbackLeavesNoAlertOrEvent() {
        var alertPort = alertPort();
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            alertPort.apply(monitored(), null, openDecision());
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(count("alert")).isZero();
        assertThat(count("outbox_event")).isZero();
    }

    @Test
    void concurrentAlertOpensWriteOnlyOneEvent() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> { start.await(); alertPort().apply(monitored(), null, openDecision()); return null; });
            var second = pool.submit(() -> { start.await(); alertPort().apply(monitored(), null, openDecision()); return null; });
            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }

        assertThat(count("alert")).isEqualTo(1);
        assertThat(count("outbox_event")).isEqualTo(1);
    }

    @Test
    void alertCloseWritesItsEventOnlyWhenTheRowChanges() {
        var alerts = alertPort();
        alerts.apply(monitored(), null, openDecision());
        var close = new AlertPolicy.Decision(Map.of(AlertType.OVER_SPEED,
                new AlertPolicy.Change(AlertPolicy.Action.CLOSE, null, null)), false, false);
        alerts.apply(monitored(), null, close);
        alerts.apply(monitored(), null, close);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event WHERE type = 'AlertOpened'")
                .query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event WHERE type = 'AlertClosed'")
                .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void signupStoresOnlyAccountIdAndPlanInEventData() {
        var command = new SignupCommand("New fleet", Plan.FLEET, "Admin", "admin@example.invalid",
                "password", 0, 1, null, null);
        new JdbcSignupAdapter(jdbc, event -> { }).createPendingAccount(command, "keycloak-user");

        assertThat(count("outbox_event")).isEqualTo(1);
        String data = jdbc.sql("SELECT data::text FROM outbox_event").query(String.class).single();
        assertThat(data).contains("\"plan\": \"FLEET\"").doesNotContain("email", "Admin", "password");
    }

    @Test
    void signsTheExactBytesReceivedByTheWebhook() throws Exception {
        byte[][] received = new byte[1][];
        String[] signature = new String[1];
        startServer(exchange -> {
            received[0] = exchange.getRequestBody().readAllBytes();
            signature[0] = exchange.getRequestHeaders().getFirst("X-FleetPulse-Signature");
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        insertEvent();

        publisher().publishNext();

        assertThat(signature[0]).isEqualTo("sha256=" + sign(received[0]));
        assertThat(new String(received[0], StandardCharsets.UTF_8))
                .contains("\"type\": \"AccountSignedUp\"")
                .contains("\"plan\": \"FLEET\"");
    }

    @Test
    void asksForNoHttp2UpgradeBecauseN8nAnswers404() throws Exception {
        var upgrade = new AtomicReference<String>();
        startServer(exchange -> {
            upgrade.set(exchange.getRequestHeaders().getFirst("Upgrade"));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        insertEvent();

        assertThat(publisher().publishNext()).isTrue();
        assertThat(upgrade).hasNullValue();
    }

    @Test
    void receiverRecoveryDeliversPreviouslyPendingEvent() throws Exception {
        int port = reservePort();
        var publisher = publisher(port);
        insertEvent();
        publisher.publishNext();
        assertThat(attempts()).isEqualTo(1);
        jdbc.sql("UPDATE outbox_event SET next_attempt_at = NOW()").update();
        startServer(port, exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });

        publisher.publishNext();

        assertThat(sentAt()).isNotNull();
    }

    @Test
    void emptySecretLeavesEventsPending() {
        insertEvent();
        var client = new N8nWebhookClient("http://localhost:1/webhook", "");
        var publisher = new JdbcOutboxPublisher(jdbc, client);

        assertThat(publisher.publishNext()).isFalse();
        assertThat(attempts()).isZero();
    }

    @Test
    void concurrentPublishersDoNotSendTheSameLockedEvent() throws Exception {
        insertEvent();
        var requestStarted = new CountDownLatch(1);
        var releaseRequest = new CountDownLatch(1);
        var requests = new AtomicInteger();
        startServer(exchange -> {
            requests.incrementAndGet();
            requestStarted.countDown();
            try {
                if (!releaseRequest.await(2, TimeUnit.SECONDS)) throw new IOException("Timed out");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException(interrupted);
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        var firstPublisher = publisher();
        var secondPublisher = publisher();

        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> transactions.execute(status -> firstPublisher.publishNext()));
            assertThat(requestStarted.await(5, TimeUnit.SECONDS)).isTrue();
            var second = pool.submit(() -> transactions.execute(status -> secondPublisher.publishNext()));
            assertThat(second.get(5, TimeUnit.SECONDS)).isFalse();
            releaseRequest.countDown();
            first.get(5, TimeUnit.SECONDS);
        }

        assertThat(requests).hasValue(1);
    }

    @Test
    void stopsAfterEightFailures() throws Exception {
        var requests = new AtomicInteger();
        startServer(exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        insertEvent();
        var publisher = publisher();

        for (int attempt = 0; attempt < 8; attempt++) {
            transactions.executeWithoutResult(status -> publisher.publishNext());
            jdbc.sql("UPDATE outbox_event SET next_attempt_at = NOW() WHERE failed_at IS NULL").update();
        }
        transactions.executeWithoutResult(status -> publisher.publishNext());

        assertThat(attempts()).isEqualTo(8);
        assertThat(failedAt()).isNotNull();
        assertThat(requests).hasValue(8);
    }

    @Test
    void failedEventDoesNotBlockTheNextEvent() throws Exception {
        insertEvent();
        insertEvent();
        var requests = new AtomicInteger();
        startServer(exchange -> {
            int status = requests.incrementAndGet() == 1 ? 503 : 200;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });

        assertThat(publisher().publishNext()).isFalse();
        assertThat(publisher().publishNext()).isTrue();

        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event WHERE sent_at IS NOT NULL")
                .query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT SUM(attempts) FROM outbox_event")
                .query(Long.class).single()).isEqualTo(1L);
    }

    @Test
    void upgradeCanRunMoreThanOnce() {
        var migration = FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-68.sql");
        var upgrade = new ResourceDatabasePopulator(new FileSystemResource(migration));

        upgrade.execute(dataSource);
        upgrade.execute(dataSource);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event").query(Long.class).single()).isZero();
    }

    private JdbcAlertAdapter alertPort() {
        ApplicationEventPublisher events = event -> { };
        return new JdbcAlertAdapter(jdbc, events);
    }

    private MonitoredVehicle monitored() {
        return new MonitoredVehicle(fixtures.vehicleA1, fixtures.accountA, false, false, 70, Set.of(), null);
    }

    private static AlertPolicy.Decision openDecision() {
        return new AlertPolicy.Decision(Map.of(AlertType.OVER_SPEED,
                new AlertPolicy.Change(AlertPolicy.Action.OPEN, "75 km/h", Instant.now())), false, false);
    }

    private void insertEvent() {
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                VALUES ('AccountSignedUp', ?, jsonb_build_object('accountId', ?, 'plan', 'FLEET'))
                """).param(fixtures.accountA).param(fixtures.accountA).update();
    }

    private JdbcOutboxPublisher publisher() {
        return publisher(server.getAddress().getPort());
    }

    private JdbcOutboxPublisher publisher(int port) {
        return new JdbcOutboxPublisher(jdbc, new N8nWebhookClient("http://localhost:" + port + "/webhook", SECRET));
    }

    private void startServer(com.sun.net.httpserver.HttpHandler handler) throws Exception {
        startServer(0, handler);
    }

    private void startServer(int port, com.sun.net.httpserver.HttpHandler handler) throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", port), 0);
        server.createContext("/webhook/fleetpulse-events", handler);
        server.start();
    }

    private static int reservePort() throws Exception {
        try (var socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static String sign(byte[] bytes) throws NoSuchAlgorithmException, InvalidKeyException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(bytes));
    }

    private long count(String table) {
        return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
    }

    private int attempts() {
        return jdbc.sql("SELECT attempts FROM outbox_event").query(Integer.class).single();
    }

    private Instant sentAt() {
        return jdbc.sql("SELECT sent_at FROM outbox_event")
                .query((rs, row) -> rs.getObject(1, java.time.OffsetDateTime.class).toInstant()).single();
    }

    private Instant failedAt() {
        return jdbc.sql("SELECT failed_at FROM outbox_event")
                .query((rs, row) -> rs.getObject(1, java.time.OffsetDateTime.class).toInstant()).single();
    }
}
