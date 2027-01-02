package com.fleetpulse.coreapi.adapters.out.places;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.place.Address;
import com.fleetpulse.coreapi.domain.place.FoundPlace;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.RedisFixtures;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The saved addresses and the turn to ask, with a false Photon (FTW-306). */
@Testcontainers(disabledWithoutDocker = true)
class SavedAddressFinderTests {
    private static final Address AMAZONAS =
            new Address("Avenida Amazonas", "Parque El Ejido", "La Mariscal", "Quito", "Pichincha");
    private static final String FOUND = """
            {"features":[
            {"properties":{"osm_key":"highway","name":"Avenida Amazonas","district":"La Mariscal","city":"Quito",
             "state":"Pichincha"}},
            {"properties":{"osm_key":"leisure","name":"Parque El Ejido","city":"Quito"}}]}
            """;

    private static final FoundPlace QUITO_FOUND = new FoundPlace("Quito", null, null, "Pichincha", -0.22, -78.51);
    private static final String QUITO = """
            {"features":[{"geometry":{"coordinates":[-78.51,-0.22]},"properties":{"name":"Quito","state":"Pichincha"}}]}
            """;

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    @Container
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    private final List<Long> requests = new CopyOnWriteArrayList<>();
    private volatile String answer = FOUND;
    private volatile int status = 200;
    private HttpServer photon;
    private LettuceConnectionFactory connections;
    private SavedAddressFinder addresses;

    @BeforeEach
    void start() throws IOException {
        photon = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        photon.createContext("/", exchange -> {
            requests.add(System.nanoTime());
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        photon.start();
        connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(FleetPulseContainers.REDIS_PORT));
        connections.afterPropertiesSet();
        var redis = new StringRedisTemplate(connections);
        RedisFixtures.clear(redis);
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        jdbc.sql("DELETE FROM address").update();
        addresses = new SavedAddressFinder(jdbc, redis, "http://localhost:" + photon.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        photon.stop(0);
        connections.destroy();
    }

    @Test
    void theSamePlaceIsAskedOnce() {
        assertThat(addresses.find(-0.20101, -78.49201)).isEqualTo(AMAZONAS);
        assertThat(addresses.find(-0.20099, -78.49199)).isEqualTo(AMAZONAS);
        assertThat(requests).hasSize(1);
    }

    @Test
    void twoPeopleWithTheSamePlaceMakeOneRequest() {
        var first = CompletableFuture.supplyAsync(() -> addresses.find(-0.201, -78.492));
        var second = CompletableFuture.supplyAsync(() -> addresses.find(-0.201, -78.492));

        assertThat(List.of(first.join(), second.join())).containsOnly(AMAZONAS);
        assertThat(requests).hasSize(1);
    }

    @Test
    void anotherPlaceWaitsOneSecond() {
        addresses.find(-0.201, -78.492);
        addresses.find(-0.202, -78.492);

        assertThat(requests).hasSize(2);
        assertThat(requests.get(1) - requests.get(0)).isGreaterThanOrEqualTo(1_000_000_000L);
    }

    @Test
    void aPlaceWithoutDataIsSavedToo() {
        answer = "{\"features\":[]}";

        assertThat(addresses.find(-0.5, -91.5)).isEqualTo(Address.UNKNOWN);
        assertThat(addresses.find(-0.5, -91.5)).isEqualTo(Address.UNKNOWN);
        assertThat(requests).hasSize(1);
    }

    @Test
    void aFailureIsNotSaved() {
        status = 503;
        assertThat(addresses.find(-0.201, -78.492)).isEqualTo(Address.UNKNOWN);

        status = 200;
        assertThat(addresses.find(-0.201, -78.492)).isEqualTo(AMAZONAS);
    }

    @Test
    void theSameTextIsSearchedOnce() {
        answer = QUITO;

        assertThat(addresses.search(" Quito ")).containsExactly(QUITO_FOUND);
        assertThat(addresses.search("quito")).containsExactly(QUITO_FOUND);
        assertThat(requests).hasSize(1);
    }

    @Test
    void aSearchThatFailsIsNotSaved() {
        status = 503;
        assertThat(addresses.search("quito")).isEmpty();

        status = 200;
        answer = QUITO;
        assertThat(addresses.search("quito")).hasSize(1);
    }

    @Test
    void withoutRedisTheAnswerIsEmpty() {
        connections.destroy();

        assertThat(addresses.search("quito")).isEmpty();
        assertThat(addresses.find(-0.201, -78.492)).isEqualTo(Address.UNKNOWN);
        assertThat(requests).isEmpty();
    }
}
