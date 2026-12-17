package com.fleetpulse.gpsgateway.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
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
    private static final DeviceIdentity DEVICE = new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID());

    private final List<Position> published = new ArrayList<>();
    private final IngestOsmandPositionUseCase useCase = new IngestOsmandPositionUseCase(
            imei -> "111".equals(imei) ? Optional.of(DEVICE) : Optional.empty(),
            (device, position) -> {
                assertThat(device).isEqualTo(DEVICE);
                published.add(position);
            },
            Clock.fixed(NOW, ZoneOffset.UTC));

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
        IngestOsmandPositionUseCase strict = new IngestOsmandPositionUseCase(
                imei -> {
                    throw new AssertionError("invalid data must be rejected before the database lookup");
                },
                (device, position) -> published.add(position),
                Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> strict.execute("111", 91, 0, NOW.getEpochSecond(), null, null))
                .isInstanceOf(InvalidPositionException.class);
    }
}
