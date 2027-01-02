package com.fleetpulse.coreapi.adapters.out.places;

import com.fleetpulse.coreapi.domain.place.Address;
import com.fleetpulse.coreapi.domain.place.FoundPlace;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Asks Photon what is near a position, or where a written place is. It only sends the two numbers or the text. */
final class PhotonClient {
    static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final Logger log = LoggerFactory.getLogger(PhotonClient.class);
    private static final JsonMapper JSON = new JsonMapper();
    /** Ecuador with its borders, as west, south, east and north. */
    private static final String ECUADOR = "-92,-5.1,-75,1.8";
    /** Not the provinces and cantons: "Quito" would come two times, and nobody drives to the middle of one. */
    private static final String LAYERS = "&layer=city&layer=district&layer=locality&layer=street&layer=house";
    private static final int PLACES = 5;

    private final RestClient client;
    private final String baseUrl;

    PhotonClient(String baseUrl) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        requests.setReadTimeout(TIMEOUT);
        client = RestClient.builder().requestFactory(requests)
                .defaultHeader(HttpHeaders.USER_AGENT, "fleetpulse").build();
    }

    /** Empty when Photon did not answer. {@link Address#UNKNOWN} when it has no data of that place. */
    Optional<Address> reverse(BigDecimal lat, BigDecimal lon) {
        return ask("/reverse?lat=" + lat.toPlainString() + "&lon=" + lon.toPlainString() + "&limit=5")
                .map(PhotonClient::address);
    }

    /** The cities first. Empty when Photon did not answer. */
    Optional<List<FoundPlace>> search(String text) {
        // Some results are the same place two times, so it asks for more than it gives.
        return ask("/api?q=" + UriUtils.encode(text, StandardCharsets.UTF_8) + "&limit=8&bbox=" + ECUADOR + LAYERS)
                .map(PhotonClient::places);
    }

    private Optional<JsonNode> ask(String query) {
        try {
            URI uri = URI.create(baseUrl + query);
            // Bytes: without a charset in the answer, a String would break the accents.
            byte[] response = client.get().uri(uri).retrieve().body(byte[].class);
            return response == null ? Optional.empty() : Optional.of(JSON.readTree(response).required("features"));
        } catch (RuntimeException failure) {
            log.warn("Photon did not answer: {}", failure.getMessage());
            return Optional.empty();
        }
    }

    /** The results come from near to far, so the first one with each part wins. */
    private static Address address(JsonNode features) {
        String street = null;
        String nearPlace = null;
        String area = null;
        String city = null;
        String province = null;
        for (JsonNode feature : features) {
            JsonNode found = feature.path("properties");
            String name = found.path("name").asString(null);
            boolean isStreet = "highway".equals(found.path("osm_key").asString());
            if (street == null) {
                // A speed camera or a bus stop is also "highway", and it has its street.
                street = found.path("street").asString(isStreet ? name : null);
            }
            if (nearPlace == null && !isStreet) {
                nearPlace = name;
            }
            if (area == null) {
                area = found.path("district").asString(found.path("locality").asString(null));
            }
            if (city == null) {
                city = found.path("city").asString(null);
            }
            if (province == null) {
                province = found.path("state").asString(null);
            }
        }
        return new Address(street, nearPlace, area, city, province);
    }

    private static List<FoundPlace> places(JsonNode features) {
        var found = new LinkedHashMap<String, FoundPlace>();
        // Photon puts a street before the city of the same name when the person writes it without accents.
        var citiesFirst = features.valueStream()
                .filter(feature -> "EC".equals(feature.path("properties").path("countrycode").asString("EC")))
                .sorted(Comparator.comparing(feature -> !"city".equals(feature.path("properties").path("type").asString())))
                .toList();
        for (JsonNode feature : citiesFirst) {
            JsonNode place = feature.path("properties");
            JsonNode position = feature.path("geometry").path("coordinates");
            String name = place.path("name").asString(null);
            String street = place.path("street").asString(null);
            String city = place.path("city").asString(null);
            String province = place.path("state").asString(null);
            if (name != null) {
                found.putIfAbsent(String.join("|", name, street, city, province), new FoundPlace(
                        name, street, city, province, position.path(1).asDouble(), position.path(0).asDouble()));
            }
        }
        return found.values().stream().limit(PLACES).toList();
    }
}
