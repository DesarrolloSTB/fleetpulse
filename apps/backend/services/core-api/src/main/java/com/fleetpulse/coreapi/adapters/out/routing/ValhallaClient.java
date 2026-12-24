package com.fleetpulse.coreapi.adapters.out.routing;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls Valhalla's truck routing endpoint and decodes its polyline6 shape. */
final class ValhallaClient {
    private static final Logger log = LoggerFactory.getLogger(ValhallaClient.class);
    private static final JsonMapper JSON = new JsonMapper();

    private final RestClient client;
    private final URI routeUri;

    ValhallaClient(String baseUrl) {
        routeUri = URI.create(baseUrl.replaceAll("/+$", "") + "/route");
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(6));
        client = RestClient.builder().requestFactory(requests).build();
    }

    Optional<RouteCalculation> route(Place origin, Place destination) {
        try {
            String body = JSON.writeValueAsString(Map.of(
                    "locations", List.of(location(origin), location(destination)),
                    "costing", "truck"));
            String response = client.post().uri(routeUri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            return response == null ? Optional.empty() : parse(response);
        } catch (RuntimeException failure) {
            log.warn("Valhalla did not answer: {}", failure.getMessage());
            return Optional.empty();
        }
    }

    private static Map<String, Double> location(Place place) {
        return Map.of("lat", place.lat(), "lon", place.lon());
    }

    private static Optional<RouteCalculation> parse(String body) {
        JsonNode root = JSON.readTree(body);
        JsonNode trip = root.path("trip");
        JsonNode summary = trip.path("summary");
        JsonNode legs = trip.path("legs");
        if (!summary.hasNonNull("length") || !summary.hasNonNull("time")
                || !legs.isArray() || legs.size() == 0) {
            return Optional.empty();
        }
        List<List<Double>> coordinates = new ArrayList<>();
        for (JsonNode leg : legs) {
            JsonNode shape = leg.get("shape");
            if (shape == null || shape.asString().isBlank()) {
                return Optional.empty();
            }
            coordinates.addAll(PolylineDecoder.decode(shape.asString(), 6));
        }
        if (coordinates.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new RouteCalculation(
                new LineString(coordinates),
                summary.get("length").asDouble(),
                summary.get("time").asDouble() / 60.0,
                CalculationType.TRUCK));
    }
}
