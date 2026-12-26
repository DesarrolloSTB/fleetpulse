package com.fleetpulse.coreapi.adapters.out.places;

import com.fleetpulse.coreapi.application.port.out.AddressPort;
import com.fleetpulse.coreapi.domain.place.Address;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads the saved addresses first, and asks Photon only for a new place. */
@Component
public class SavedAddressFinder implements AddressPort {
    private static final Logger log = LoggerFactory.getLogger(SavedAddressFinder.class);
    private static final String TURN = "places:turn";
    private static final int TRIES = 30;

    private final JdbcClient jdbc;
    private final StringRedisTemplate redis;
    private final PhotonClient photon;

    public SavedAddressFinder(JdbcClient jdbc, StringRedisTemplate redis,
                              @Value("${fleetpulse.places.url:https://photon.komoot.io}") String url) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.photon = new PhotonClient(url);
    }

    /** It waits up to 3 seconds for its turn. Another request can save the same place while this one waits. */
    @Override
    public Address find(double lat, double lon) {
        BigDecimal roundLat = round(lat);
        BigDecimal roundLon = round(lon);
        try {
            for (int i = 0; i < TRIES; i++) {
                Optional<Address> saved = saved(roundLat, roundLon);
                if (saved.isPresent()) {
                    return saved.get();
                }
                if (takeTurn()) {
                    return ask(roundLat, roundLon);
                }
                Thread.sleep(100);
            }
            log.warn("Too many new places to ask now");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            log.warn("No address: {}", failure.getMessage());
        }
        return Address.UNKNOWN;
    }

    /** 4 decimals are about 11 m. */
    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    private Optional<Address> saved(BigDecimal lat, BigDecimal lon) {
        return jdbc.sql("SELECT street, near_place, city FROM address WHERE lat = :lat AND lon = :lon")
                .param("lat", lat).param("lon", lon)
                .query((row, n) -> new Address(
                        row.getString("street"), row.getString("near_place"), row.getString("city")))
                .optional();
    }

    /** Photon is free and asks for fair use: one request at a time, for all the copies of core-api. */
    private boolean takeTurn() {
        return Boolean.TRUE.equals(
                redis.opsForValue().setIfAbsent(TURN, "1", PhotonClient.TIMEOUT.multipliedBy(2)));
    }

    private Address ask(BigDecimal lat, BigDecimal lon) {
        Optional<Address> answer = photon.reverse(lat, lon);
        answer.ifPresent(address -> save(lat, lon, address));
        redis.expire(TURN, Duration.ofSeconds(1)); // the next request waits one second
        return answer.orElse(Address.UNKNOWN);
    }

    private void save(BigDecimal lat, BigDecimal lon, Address address) {
        jdbc.sql("""
                INSERT INTO address (lat, lon, street, near_place, city)
                VALUES (:lat, :lon, :street, :nearPlace, :city)
                ON CONFLICT DO NOTHING
                """).param("lat", lat).param("lon", lon).param("street", address.street())
                .param("nearPlace", address.nearPlace()).param("city", address.city()).update();
    }
}
