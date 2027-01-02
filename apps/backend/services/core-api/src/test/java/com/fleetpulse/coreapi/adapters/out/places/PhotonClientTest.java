package com.fleetpulse.coreapi.adapters.out.places;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fleetpulse.coreapi.domain.place.Address;
import com.fleetpulse.coreapi.domain.place.FoundPlace;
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

        assertThat(ask()).contains(new Address("Avenida Amazonas", "Parque El Ejido", null, "Quito", null));
    }

    @Test
    void aHouseGivesItsStreetAndNoNearPlace() {
        answer = """
                {"features":[{"properties":{"osm_key":"building","housenumber":"12","street":"Tarqui"}}]}
                """;

        assertThat(ask()).contains(new Address("Tarqui", null, null, null, null));
    }

    @Test
    void aDistrictIsTheAreaAndTheStateIsTheProvince() {
        answer = """
                {"features":[
                {"properties":{"osm_key":"building","street":"Tarqui","district":"La Mariscal","city":"Quito",
                 "state":"Pichincha"}},
                {"properties":{"osm_key":"building","street":"Tarqui","district":"La Floresta","city":"Quito",
                 "state":"Pichincha"}}]}
                """;

        assertThat(ask()).contains(new Address("Tarqui", null, "La Mariscal", "Quito", "Pichincha"));
    }

    @Test
    void withoutADistrictTheLocalityIsTheArea() {
        answer = """
                {"features":[{"properties":{"osm_key":"building","street":"Tarqui","locality":"La Floresta",
                 "city":"Quito","state":"Pichincha"}}]}
                """;

        assertThat(ask()).contains(new Address("Tarqui", null, "La Floresta", "Quito", "Pichincha"));
    }

    @Test
    void aSpeedCameraIsNotAStreet() {
        answer = """
                {"features":[
                {"properties":{"osm_key":"waterway","name":"Quebrada Cuchucu","city":"Mulaló"}},
                {"properties":{"osm_key":"highway","name":"Radar","street":"Vía Alóag Latacunga","city":"Aloasí"}}]}
                """;

        assertThat(ask()).contains(new Address("Vía Alóag Latacunga", "Quebrada Cuchucu", null, "Mulaló", null));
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

    @Test
    void aSearchSendsOnlyTheTextAndStaysInEcuador() {
        search("San José & Co");

        assertThat(requests).containsExactly("/api?q=San%20Jos%C3%A9%20%26%20Co&limit=8&bbox=-92,-5.1,-75,1.8"
                + "&layer=city&layer=district&layer=locality&layer=street&layer=house fleetpulse");
    }

    @Test
    void aSearchGivesEachPlaceOnce() {
        answer = """
                {"features":[
                {"geometry":{"coordinates":[-78.51,-0.22]},"properties":{"name":"Quito","county":"Quito","state":"Pichincha"}},
                {"geometry":{"coordinates":[-78.48,-0.17]},
                 "properties":{"name":"Plaza","street":"Avenida Amazonas","city":"Quito","state":"Pichincha"}},
                {"geometry":{"coordinates":[-78.49,-0.18]},
                 "properties":{"name":"Plaza","street":"Avenida Amazonas","city":"Quito","state":"Pichincha"}},
                {"geometry":{"coordinates":[-78.4,-0.1]},"properties":{"street":"Without a name"}}]}
                """;

        assertThat(search("quito")).contains(List.of(
                new FoundPlace("Quito", null, null, "Pichincha", -0.22, -78.51),
                new FoundPlace("Plaza", "Avenida Amazonas", "Quito", "Pichincha", -0.17, -78.48)));
    }

    @Test
    void aSearchThatFailsIsNotAnAnswer() {
        status = 503;

        assertThat(search("quito")).isEmpty();
    }

    @Test
    void putsTheCitiesFirstAndLeavesOutOtherCountries() {
        answer = """
                {"features":[
                {"geometry":{"coordinates":[-78.1,0.9]},
                 "properties":{"name":"Tulcan","type":"street","city":"Maldonado","countrycode":"EC"}},
                {"geometry":{"coordinates":[-77.5,0.97]},
                 "properties":{"name":"Tulcan","type":"locality","city":"Iles","countrycode":"CO"}},
                {"geometry":{"coordinates":[-77.72,0.81]},
                 "properties":{"name":"Tulcán","type":"city","state":"Carchi","countrycode":"EC"}}]}
                """;

        assertThat(search("tulcan").orElseThrow()).extracting(FoundPlace::name, FoundPlace::city)
                .containsExactly(tuple("Tulcán", null), tuple("Tulcan", "Maldonado"));
    }

    private Optional<Address> ask() {
        return client().reverse(new BigDecimal("-0.2010"), new BigDecimal("-78.4920"));
    }

    private Optional<List<FoundPlace>> search(String text) {
        return client().search(text);
    }

    private PhotonClient client() {
        return new PhotonClient("http://localhost:" + server.getAddress().getPort() + "/");
    }
}
