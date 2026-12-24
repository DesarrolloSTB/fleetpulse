package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads and writes place and GeoJSON LineString jsonb columns as text, like JdbcSosAdapter. */
final class RouteJson {
    private static final JsonMapper JSON = new JsonMapper();

    private RouteJson() {
    }

    static String writePlace(Place place) {
        Map<String, Object> json = new LinkedHashMap<>();
        if (place.name() != null) {
            json.put("name", place.name());
        }
        json.put("lat", place.lat());
        json.put("lon", place.lon());
        return JSON.writeValueAsString(json);
    }

    static String writeGeometry(LineString line) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("type", "LineString");
        json.put("coordinates", line.coordinates());
        return JSON.writeValueAsString(json);
    }

    static Place readPlace(String json) {
        JsonNode node = JSON.readTree(json);
        String name = node.hasNonNull("name") ? node.get("name").asString() : null;
        return new Place(name, node.get("lat").asDouble(), node.get("lon").asDouble());
    }

    static LineString readGeometry(String json) {
        JsonNode coordinates = JSON.readTree(json).get("coordinates");
        List<List<Double>> points = new ArrayList<>();
        for (JsonNode pair : coordinates) {
            points.add(List.of(pair.get(0).asDouble(), pair.get(1).asDouble()));
        }
        return new LineString(points);
    }
}
