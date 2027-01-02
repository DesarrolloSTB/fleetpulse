package com.fleetpulse.coreapi.adapters.out.places;

import com.fleetpulse.coreapi.application.port.out.AddressPort;
import com.fleetpulse.coreapi.domain.place.Address;
import com.fleetpulse.coreapi.domain.place.FoundPlace;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Reads the saved answers first, and asks Photon only for a new place or a new text. */
@Component
public class SavedAddressFinder implements AddressPort {
    private static final String SEARCH = "places:search:";
    private static final Duration KEPT = Duration.ofDays(30);
    private static final JsonMapper JSON = new JsonMapper();

    private final JdbcClient jdbc;
    private final StringRedisTemplate redis;
    private final PhotonClient photon;
    private final PhotonTurn turn;

    public SavedAddressFinder(JdbcClient jdbc, StringRedisTemplate redis,
                              @Value("${fleetpulse.places.url:https://photon.komoot.io}") String url) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.photon = new PhotonClient(url);
        this.turn = new PhotonTurn(redis);
    }

    @Override
    public Address find(double lat, double lon) {
        BigDecimal roundLat = round(lat);
        BigDecimal roundLon = round(lon);
        return turn.savedOrAsk(() -> saved(roundLat, roundLon), () -> {
            Optional<Address> answer = photon.reverse(roundLat, roundLon);
            answer.ifPresent(address -> save(roundLat, roundLon, address));
            return answer;
        }).orElse(Address.UNKNOWN);
    }

    @Override
    public List<FoundPlace> search(String written) {
        String text = written.strip().toLowerCase(Locale.ROOT);
        return turn.savedOrAsk(() -> savedSearch(text), () -> {
            Optional<List<FoundPlace>> answer = photon.search(text);
            answer.ifPresent(places -> redis.opsForValue().set(SEARCH + text, JSON.writeValueAsString(places), KEPT));
            return answer;
        }).orElse(List.of());
    }

    /** 4 decimals are about 11 m. */
    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    private Optional<List<FoundPlace>> savedSearch(String text) {
        return Optional.ofNullable(redis.opsForValue().get(SEARCH + text))
                .map(json -> List.of(JSON.readValue(json, FoundPlace[].class)));
    }

    private Optional<Address> saved(BigDecimal lat, BigDecimal lon) {
        return jdbc.sql("SELECT street, near_place, area, city, province FROM address WHERE lat = :lat AND lon = :lon")
                .param("lat", lat).param("lon", lon)
                .query((row, n) -> new Address(row.getString("street"), row.getString("near_place"),
                        row.getString("area"), row.getString("city"), row.getString("province")))
                .optional();
    }

    private void save(BigDecimal lat, BigDecimal lon, Address address) {
        jdbc.sql("""
                INSERT INTO address (lat, lon, street, near_place, area, city, province)
                VALUES (:lat, :lon, :street, :nearPlace, :area, :city, :province)
                ON CONFLICT DO NOTHING
                """).param("lat", lat).param("lon", lon).param("street", address.street())
                .param("nearPlace", address.nearPlace()).param("area", address.area())
                .param("city", address.city()).param("province", address.province()).update();
    }
}
