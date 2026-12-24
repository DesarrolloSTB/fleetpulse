package com.fleetpulse.coreapi.adapters.out.routing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RouteCalculatorFallbackTest {
    private static final Place ORIGIN = new Place("A", 0.0, 0.0);
    private static final Place DESTINATION = new Place("B", 0.0, 1.0);
    private static final String OSRM_OK = """
            {"code":"Ok","routes":[{"geometry":{"type":"LineString",
            "coordinates":[[0.0,0.0],[1.0,0.0]]},"distance":1200.0,"duration":600.0}]}
            """;

    @Test
    void truckRouteComesFromValhalla() throws IOException {
        HttpServer server = server(exchange -> respond(exchange, 200, """
                {"trip":{"summary":{"length":4.5,"time":720},"legs":[{"shape":"__upzA_kk~SSg@"}]}}
                """));
        try {
            RouteCalculation result = calculator(server).calculate(ORIGIN, DESTINATION, CalculationType.TRUCK);

            assertThat(result.calculationType()).isEqualTo(CalculationType.TRUCK);
            assertThat(result.distanceKm()).isEqualTo(4.5);
            assertThat(result.durationMin()).isEqualTo(12.0);
            assertThat(result.geometry().coordinates()).hasSize(2);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void truckFailureFallsBackToOsrmCarRoute() throws IOException {
        AtomicInteger requests = new AtomicInteger();
        HttpServer server = server(exchange -> {
            requests.incrementAndGet();
            if (exchange.getRequestURI().getPath().equals("/route")) {
                respond(exchange, 503, "upstream unavailable");
            } else {
                respond(exchange, 200, OSRM_OK);
            }
        });
        try {
            RouteCalculation result = calculator(server).calculate(ORIGIN, DESTINATION, CalculationType.TRUCK);

            assertThat(result.calculationType()).isEqualTo(CalculationType.CAR);
            assertThat(result.distanceKm()).isEqualTo(1.2);
            assertThat(result.durationMin()).isEqualTo(10.0);
            assertThat(result.geometry().coordinates()).containsExactly(
                    List.of(0.0, 0.0), List.of(1.0, 0.0));
            assertThat(requests.get()).isEqualTo(2);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void bothServicesFailingFallsBackToStraightLineAtFortyKmh() throws IOException {
        HttpServer server = server(exchange -> respond(exchange, 500, "down"));
        try {
            RouteCalculation result = calculator(server).calculate(ORIGIN, DESTINATION, CalculationType.TRUCK);

            assertThat(result.calculationType()).isEqualTo(CalculationType.STRAIGHT_LINE);
            assertThat(result.geometry().coordinates()).containsExactly(
                    List.of(0.0, 0.0), List.of(1.0, 0.0));
            assertThat(result.distanceKm()).isCloseTo(111.195, within(0.01));
            assertThat(result.durationMin()).isCloseTo(result.distanceKm() / 40.0 * 60.0, within(0.0001));
        } finally {
            server.stop(0);
        }
    }

    /** The public OSRM server answers gzip but names it deflate, so Java cannot read it. */
    @Test
    void osrmIsNeverAskedForACompressedAnswer() throws IOException {
        List<String> encodings = new ArrayList<>();
        HttpServer server = server(exchange -> {
            encodings.add(exchange.getRequestHeaders().getFirst("Accept-Encoding"));
            respond(exchange, 200, OSRM_OK);
        });
        try {
            calculator(server).calculate(ORIGIN, DESTINATION, CalculationType.CAR);

            assertThat(encodings).hasSize(1).containsOnlyNulls();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void straightLineNeverCallsAnyService() throws IOException {
        AtomicInteger requests = new AtomicInteger();
        HttpServer server = server(exchange -> {
            requests.incrementAndGet();
            respond(exchange, 200, OSRM_OK);
        });
        try {
            RouteCalculation result = calculator(server).calculate(
                    ORIGIN, DESTINATION, CalculationType.STRAIGHT_LINE);

            assertThat(result.calculationType()).isEqualTo(CalculationType.STRAIGHT_LINE);
            assertThat(requests.get()).isZero();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void decodesValhallaPrecisionSixPolyline() {
        List<List<Double>> points = PolylineDecoder.decode("__upzA_kk~SSg@", 6);

        assertThat(points).hasSize(2);
        assertThat(points.get(0).get(0)).isCloseTo(11.0, within(0.000001));
        assertThat(points.get(0).get(1)).isCloseTo(48.0, within(0.000001));
        assertThat(points.get(1).get(0)).isCloseTo(11.00002, within(0.000001));
        assertThat(points.get(1).get(1)).isCloseTo(48.00001, within(0.000001));
    }

    private static FallbackRouteCalculator calculator(HttpServer server) {
        String url = "http://localhost:" + server.getAddress().getPort();
        return new FallbackRouteCalculator(url, url);
    }

    private static HttpServer server(HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", handler);
        server.start();
        return server;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
