package com.fleetpulse.gpsgateway.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** One truck with a GPS and the phone of its driver: the map and the history follow only one of them (FTW-289). */
class BackupPhoneTest {
    private static final Instant START = Instant.parse("2026-12-25T12:00:00Z");
    private static final DeviceIdentity GPS =
            new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID(), Plan.BUSINESS, "GT06");
    private static final DeviceIdentity PHONE =
            new DeviceIdentity(GPS.vehicleId(), GPS.accountId(), Plan.BUSINESS, "PHONE", true);
    /** One degree of latitude is 111 km, so this is about 2 km. */
    private static final double FAR = 0.02;

    private final Clock clock = mock();
    private final List<String> history = new ArrayList<>();
    private final List<DeviceStatus> phoneStatuses = new ArrayList<>();
    private final List<Instant> stops = new ArrayList<>();
    private final InMemoryGpsTraces traces = new InMemoryGpsTraces();
    private final IngestTrackerDataUseCase tracker = new IngestTrackerDataUseCase(
            imei -> Optional.of(GPS),
            vehicleId -> null,
            (device, position, movement) -> { },
            (device, status) -> {
                if (device.equals(PHONE)) {
                    phoneStatuses.add(status);
                }
            },
            (device, position, expiresAt) -> history.add(
                    device.type() + " " + Duration.between(START, position.recordedAt()).toSeconds()),
            traces, clock);
    private final TrackerTokenPort tokens = (imei, token) -> Optional.of(PHONE);
    private final IngestPhonePositionsUseCase phone = new IngestPhonePositionsUseCase(tokens, tracker, traces, clock);
    private final RecordPhoneStopUseCase phoneStop =
            new RecordPhoneStopUseCase(tokens, (device, at) -> stops.add(at), traces);

    @Test
    void whileTheGpsReportsThePhoneAddsNothing() {
        gps(0, true);
        assertThat(phone(5, 0)).isFalse();
        gps(10, true);
        assertThat(phone(15, 0)).isFalse();

        assertThat(history).containsExactly("GT06 0", "GT06 10");
        assertThat(phoneStatuses).isEmpty();
    }

    @Test
    void thePhoneOfTheTruckTakesOverUntilTheGpsComesBack() {
        gps(0, true);
        phone(5, 0);
        assertThat(phone(100, 0)).isFalse();
        assertThat(phone(130, FAR)).isTrue();
        assertThat(phone(200, 2 * FAR)).isTrue();
        gps(210, true);
        assertThat(phone(215, 2 * FAR)).isFalse();

        assertThat(history).containsExactly("GT06 0", "PHONE 130", "PHONE 200", "GT06 210");
        assertThat(phoneStatuses).hasSize(2);
    }

    @Test
    void thePointsThatTheGpsKeptAreNotSavedAgainForThatTime() {
        gps(0, true);
        phone(130, 0);
        phone(200, 0);
        at(300);
        tracker.position(position(300, 0, true));
        tracker.position(position(60, 0, true));
        tracker.position(position(150, 0, true));

        assertThat(history).containsExactly("GT06 0", "PHONE 130", "PHONE 200", "GT06 300", "GT06 60");
    }

    @Test
    void aPhoneFarFromTheTruckIsNotUsedUntilItIsNextToIt() {
        gps(0, true);
        phone(5, FAR);
        assertThat(phone(130, FAR)).isFalse();
        assertThat(phone(600, 2 * FAR)).isFalse();
        assertThat(phone(900, 0)).isTrue();
        assertThat(phone(1000, FAR)).isTrue();

        assertThat(history).containsExactly("GT06 0", "PHONE 900", "PHONE 1000");
    }

    @Test
    void aParkedTruckWaitsSevenMinutesAndItsEngineReportsCount() {
        gps(0, false);
        assertThat(phone(200, 0)).isFalse();
        at(300);
        tracker.status("gps", new DeviceStatus(false, 100, true));
        assertThat(phone(600, 0)).isFalse();
        assertThat(phone(730, 0)).isTrue();
    }

    @Test
    void aGpsWithoutSatellitesIsSilentWhenTheEngineIsOn() {
        gps(0, true);
        at(125);
        tracker.status("gps", new DeviceStatus(true, 100, true));
        assertThat(phone(130, 0)).isTrue();
    }

    @Test
    void aGpsThatNeverFoundItsLocationDoesNotBlockThePhone() {
        at(0);
        tracker.status("gps", new DeviceStatus(true, 100, true));
        assertThat(phone(5, 0)).isTrue();
    }

    @Test
    void thePhoneIsTheMainDeviceWhenTheGpsNeverReported() {
        assertThat(phone(0, 0)).isTrue();
        assertThat(phone(10, 0)).isTrue();
        at(20);
        tracker.position(position(5, 0, true));
        tracker.position(position(20, 0, true));
        assertThat(history).containsExactly("PHONE 0", "PHONE 10", "GT06 20");
    }

    @Test
    void aSessionThatStartsWithTheGpsAlreadySilentIsTrusted() {
        gps(0, true);
        phone(5, FAR);
        phoneStop.execute("phone", "token", START.plusSeconds(20));
        assertThat(phone(3600, FAR)).isTrue();
    }

    @Test
    void stoppingAPhoneOnStandbyDoesNotStopTheVehicle() {
        gps(0, true);
        phone(5, 0);
        phoneStop.execute("phone", "token", START.plusSeconds(20));
        assertThat(stops).isEmpty();

        phone(200, 0);
        phoneStop.execute("phone", "token", START.plusSeconds(210));
        assertThat(stops).containsExactly(START.plusSeconds(210));
    }

    private void gps(long second, boolean ignition) {
        at(second);
        tracker.position(position(second, 0, ignition));
    }

    private boolean phone(long second, double away) {
        at(second);
        return phone.execute("phone", "token", List.of(position(second, away, null)), 80);
    }

    private void at(long second) {
        when(clock.instant()).thenReturn(START.plusSeconds(second));
    }

    private static Position position(long second, double away, Boolean ignition) {
        return new Position("111", -0.18 + away, -78.46, START.plusSeconds(second), 36.0, 49.0, ignition);
    }
}
