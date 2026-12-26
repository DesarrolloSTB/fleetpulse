package com.fleetpulse.coreapi.adapters.out.places;

import com.fleetpulse.coreapi.domain.place.Address;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Asks Photon what is near a position. It only sends the two numbers. */
final class PhotonClient {
    static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final Logger log = LoggerFactory.getLogger(PhotonClient.class);
    private static final JsonMapper JSON = new JsonMapper();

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
        try {
            URI uri = URI.create(baseUrl + "/reverse?lat=" + lat.toPlainString()
                    + "&lon=" + lon.toPlainString() + "&limit=5");
            // Bytes: without a charset in the answer, a String would break the accents.
            byte[] response = client.get().uri(uri).retrieve().body(byte[].class);
            return response == null ? Optional.empty() : Optional.of(parse(response));
        } catch (RuntimeException failure) {
            log.warn("Photon did not answer: {}", failure.getMessage());
            return Optional.empty();
        }
    }

    /** The results come from near to far, so the first one with each part wins. */
    private static Address parse(byte[] body) {
        String street = null;
        String nearPlace = null;
        String city = null;
        for (JsonNode feature : JSON.readTree(body).required("features")) {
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
            if (city == null) {
                city = found.path("city").asString(null);
            }
        }
        return new Address(street, nearPlace, city);
    }
}
