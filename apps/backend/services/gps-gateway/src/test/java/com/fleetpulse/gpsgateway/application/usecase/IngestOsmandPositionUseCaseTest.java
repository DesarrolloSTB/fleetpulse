package com.fleetpulse.gpsgateway.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IngestOsmandPositionUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final DeviceIdentity DEVICE =
            new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID(), Plan.PERSONAL, "PHONE");

    private final List<Position> published = new ArrayList<>();
    private final List<String> lookups = new ArrayList<>();
    private final IngestOsmandPositionUseCase useCase = new IngestOsmandPositionUseCase(
            new IngestTrackerDataUseCase(
                    imei -> {
                        lookups.add(imei);
                        return "111".equals(imei) ? Optional.of(DEVICE) : Optional.empty();
                    },
                    vehicleId -> null,
                    (device, position, movement) -> published.add(position),
                    (device, status) -> { },
                    (device, position, expiresAt) -> { },
                    new InMemoryGpsTraces(),
                    CLOCK),
            CLOCK);

    @Test
    void publishesAPositionOfAKnownDevice() {
        useCase.execute("111", -0.22, -78.49, NOW.getEpochSecond(), null, null);
        assertThat(published).extracting(Position::imei).containsExactly("111");
    }

    @Test
    void rejectsAnUnknownImeiWithoutPublishing() {
        assertThatThrownBy(() -> useCase.execute("999", 0, 0, NOW.getEpochSecond(), null, null))
                .isInstanceOf(UnknownImeiException.class);
        assertThat(published).isEmpty();
    }

    @Test
    void anInvalidPositionNeverReachesTheDeviceLookup() {
        assertThatThrownBy(() -> useCase.execute("111", 91, 0, NOW.getEpochSecond(), null, null))
                .isInstanceOf(InvalidPositionException.class);
        assertThat(lookups).isEmpty();
    }
}
