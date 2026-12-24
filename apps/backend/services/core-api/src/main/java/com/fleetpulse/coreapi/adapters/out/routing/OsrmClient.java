package com.fleetpulse.coreapi.adapters.out.routing;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls OSRM's car routing endpoint and reads its GeoJSON geometry. */
final class OsrmClient {
    private static final Logger log = LoggerFactory.getLogger(OsrmClient.class);
    private static final JsonMapper JSON = new JsonMapper();

    private final RestClient client;
    private final String baseUrl;

    OsrmClient(String baseUrl) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(6));
        requests.enableCompression(false); // the public server names its gzip answers deflate
        client = RestClient.builder().requestFactory(requests).build();
    }

    Optional<RouteCalculation> route(Place origin, Place destination) {
        try {
            URI uri = URI.create(baseUrl + "/route/v1/driving/"
                    + point(origin) + ";" + point(destination)
                    + "?overview=full&geometries=geojson");
            String response = client.get().uri(uri).retrieve().body(String.class);
            return response == null ? Optional.empty() : parse(response);
        } catch (RuntimeException failure) {
            log.warn("Osrm did not answer: {}", failure.getMessage());
            return Optional.empty();
        }
    }

    private static String point(Place place) {
        return number(place.lon()) + "," + number(place.lat());
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static Optional<RouteCalculation> parse(String body) {
        JsonNode root = JSON.readTree(body);
        JsonNode routes = root.get("routes");
        if (!"Ok".equals(root.path("code").asString()) || routes == null
                || !routes.isArray() || routes.size() == 0) {
            return Optional.empty();
        }
        JsonNode route = routes.get(0);
        JsonNode coordinates = route.path("geometry").path("coordinates");
        if (!route.hasNonNull("distance") || !route.hasNonNull("duration")
                || !coordinates.isArray() || coordinates.size() < 2) {
            return Optional.empty();
        }
        List<List<Double>> points = new ArrayList<>();
        for (JsonNode pair : coordinates) {
            if (!pair.isArray() || pair.size() < 2) {
                return Optional.empty();
            }
            points.add(List.of(pair.get(0).asDouble(), pair.get(1).asDouble()));
        }
        return Optional.of(new RouteCalculation(
                new LineString(points),
                route.get("distance").asDouble() / 1000.0,
                route.get("duration").asDouble() / 60.0,
                CalculationType.CAR));
    }
}
