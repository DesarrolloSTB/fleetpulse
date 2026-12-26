package com.fleetpulse.coreapi.adapters.out.places;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.place.Address;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What core-api sends to Photon and reads from it, with a false local server (FTW-306). */
class PhotonClientTest {
    private final List<String> requests = new ArrayList<>();
    private int status = 200;
    private long delayMs;
    private String answer = "";
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("User-Agent"));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsOnlyThePositionAndTheNameOfTheApp() {
        ask();

        assertThat(requests).containsExactly("/reverse?lat=-0.2010&lon=-78.4920&limit=5 fleetpulse");
    }

    @Test
    void aRoadGivesTheStreetAndTheNextResultTheNearPlace() {
        answer = """
                {"features":[
                {"properties":{"osm_key":"highway","name":"Avenida Amazonas"}},
                {"properties":{"osm_key":"highway","name":"Avenida Patria","city":"Quito"}},
                {"properties":{"osm_key":"leisure","name":"Parque El Ejido","street":"Tarqui","city":"Quito"}},
                {"properties":{"osm_key":"amenity","name":"Banco"}}]}
                """;

        assertThat(ask()).contains(new Address("Avenida Amazonas", "Parque El Ejido", "Quito"));
    }

    @Test
    void aHouseGivesItsStreetAndNoNearPlace() {
        answer = """
                {"features":[{"properties":{"osm_key":"building","housenumber":"12","street":"Tarqui"}}]}
                """;

        assertThat(ask()).contains(new Address("Tarqui", null, null));
    }

    @Test
    void aSpeedCameraIsNotAStreet() {
        answer = """
                {"features":[
                {"properties":{"osm_key":"waterway","name":"Quebrada Cuchucu","city":"Mulaló"}},
                {"properties":{"osm_key":"highway","name":"Radar","street":"Vía Alóag Latacunga","city":"Aloasí"}}]}
                """;

        assertThat(ask()).contains(new Address("Vía Alóag Latacunga", "Quebrada Cuchucu", "Mulaló"));
    }

    @Test
    void aPlaceWithoutDataIsAnAnswer() {
        answer = "{\"features\":[]}";

        assertThat(ask()).contains(Address.UNKNOWN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "<html>busy</html>", "{\"message\":\"wrong\"}"})
    void anotherTextIsNotAnAnswer(String text) {
        answer = text;

        assertThat(ask()).isEmpty();
    }

    @Test
    void anErrorIsNotAnAnswer() {
        status = 503;
        assertThat(ask()).isEmpty();
    }

    @Test
    void aSlowServiceIsNotAnAnswer() {
        delayMs = 3500;
        assertThat(ask()).isEmpty();
    }

    private Optional<Address> ask() {
        return new PhotonClient("http://localhost:" + server.getAddress().getPort() + "/")
                .reverse(new BigDecimal("-0.2010"), new BigDecimal("-78.4920"));
    }
}
