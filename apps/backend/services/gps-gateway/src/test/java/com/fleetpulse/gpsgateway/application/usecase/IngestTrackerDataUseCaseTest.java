package com.fleetpulse.gpsgateway.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IngestTrackerDataUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
    private static final DeviceIdentity DEVICE =
            new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID(), Plan.PERSONAL, "GT06");
    private static final DeviceStatus STATUS = new DeviceStatus(false, 60, true);

    private final Map<DeviceIdentity, Position> positions = new HashMap<>();
    private final Map<DeviceIdentity, DeviceStatus> statuses = new HashMap<>();
    private final Map<Position, Instant> history = new HashMap<>();
    private final IngestTrackerDataUseCase useCase = new IngestTrackerDataUseCase(
            imei -> "111".equals(imei) ? Optional.of(DEVICE) : Optional.empty(),
            positions::put, statuses::put, (device, position, expiresAt) -> history.put(position, expiresAt),
            new InMemoryGpsTraces(),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void publishesThePositionAndSavesItForTheDaysOfThePlan() {
        Position position = position("111", NOW);
        useCase.position(position);
        assertThat(positions).containsExactly(Map.entry(DEVICE, position));
        assertThat(history).containsExactly(Map.entry(position, Instant.parse("2026-12-22T12:00:00Z")));
    }

    @Test
    void doesNotSaveAPositionOlderThanThePlanKeeps() {
        useCase.position(position("111", NOW.minus(Duration.ofDays(7))));
        assertThat(history).isEmpty();
    }

    @Test
    void publishesTheStatusWithoutAPosition() {
        useCase.status("111", STATUS);
        assertThat(statuses).containsExactly(Map.entry(DEVICE, STATUS));
        assertThat(positions).isEmpty();
    }

    @Test
    void rejectsAnUnknownImei() {
        assertThatThrownBy(() -> useCase.identify("999")).isInstanceOf(UnknownImeiException.class);
        assertThatThrownBy(() -> useCase.position(position("999", NOW))).isInstanceOf(UnknownImeiException.class);
        assertThatThrownBy(() -> useCase.status("999", STATUS)).isInstanceOf(UnknownImeiException.class);
        assertThat(positions).isEmpty();
        assertThat(statuses).isEmpty();
    }

    @Test
    void rejectsAPositionInTheFuture() {
        Position future = position("111", NOW.plusSeconds(301));
        assertThatThrownBy(() -> useCase.position(future)).isInstanceOf(InvalidPositionException.class);
        assertThat(positions).isEmpty();
    }

    private static Position position(String imei, Instant recordedAt) {
        return new Position(imei, -0.18, -78.46, recordedAt, 36.0, 49.0, true);
    }
}
