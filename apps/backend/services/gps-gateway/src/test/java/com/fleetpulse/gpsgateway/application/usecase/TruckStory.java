package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Plays a truck, its GPS and the phone of its driver in steps of 10 seconds, with the real use cases (FTW-352). */
final class TruckStory {
    private static final Instant START = Instant.parse("2026-12-27T12:00:00Z");
    private static final int STEP_SECONDS = 10;
    /** The longest rest of a parked GPS that we measured. */
    private static final int REST_SECONDS = 31 * 60;
    private static final double METRES_PER_DEGREE = 111_195;
    private static final int WRONG_METRES = 700;
    /** The house of the driver is 10 km to the side of the start. */
    private static final double HOME = 10_000;
    private static final DeviceIdentity GPS =
            new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID(), Plan.BUSINESS, "GT06");
    private static final DeviceIdentity PHONE =
            new DeviceIdentity(GPS.vehicleId(), GPS.accountId(), Plan.BUSINESS, "PHONE", true);

    /** Minutes of a story. The phone travels in the truck, or goes home at {@code homeKmh}. */
    record Part(int minutes, double kmh, boolean engine, boolean gps, boolean phoneOn, double homeKmh) {
        Part(int minutes, double kmh) {
            this(minutes, kmh, true, true, true, 0);
        }

        static Part parked(int minutes) {
            return new Part(minutes, 0, false, true, true, 0);
        }

        Part gpsDead() {
            return new Part(minutes, kmh, engine, false, phoneOn, homeKmh);
        }

        Part phoneOff() {
            return new Part(minutes, kmh, engine, gps, false, homeKmh);
        }

        Part phoneHome(double speed) {
            return new Part(minutes, kmh, engine, gps, phoneOn, speed);
        }
    }

    private final InMemoryGpsTraces traces = new InMemoryGpsTraces();
    private final Clock clock = new StoryClock();
    private final IngestTrackerDataUseCase tracker = new IngestTrackerDataUseCase(
            imei -> Optional.of(GPS), vehicle -> null, (device, position, movement) -> shown = position,
            (device, status) -> { }, (device, position, expiresAt) -> { }, traces, clock);
    private final IngestPhonePositionsUseCase phone =
            new IngestPhonePositionsUseCase((imei, token) -> Optional.of(PHONE), tracker, traces, clock);
    private final RecordPhoneStopUseCase stop =
            new RecordPhoneStopUseCase((imei, token) -> Optional.of(PHONE), (device, at) -> { }, traces);
    private final AnswerAboardUseCase answer =
            new AnswerAboardUseCase((imei, token) -> Optional.of(PHONE), tracker, traces, clock);

    private Position shown;
    private long second;
    private long restSeconds;
    private double truck;
    private double phoneAlong;
    private double phoneSide;
    private boolean wasOn;
    private int questions;
    private int wrongSteps;

    void play(Part part) {
        for (int step = 0; step < part.minutes() * 60 / STEP_SECONDS; step++) {
            second += STEP_SECONDS;
            truck += part.kmh() / 3.6 * STEP_SECONDS;
            double phoneKmh = movePhone(part);
            restSeconds = part.engine() ? 0 : restSeconds + STEP_SECONDS;
            if (part.gps() && (part.engine() || restSeconds % REST_SECONDS == STEP_SECONDS)) {
                tracker.position(position(truck, 0, part.kmh(), part.engine()));
            }
            if (part.phoneOn()) {
                send(phoneKmh);
            } else if (wasOn) {
                stop.execute("phone", "token", clock.instant());
            }
            wasOn = part.phoneOn();
            wrongSteps += metresAtTheEnd() > WRONG_METRES ? 1 : 0;
        }
    }

    private double movePhone(Part part) {
        if (part.homeKmh() == 0) {
            if (phoneSide == 0) {
                phoneAlong = truck;
            }
            return phoneSide == 0 ? part.kmh() : 0;
        }
        double before = phoneSide;
        phoneSide = Math.min(HOME, phoneSide + part.homeKmh() / 3.6 * STEP_SECONDS);
        return phoneSide == before ? 0 : part.homeKmh();
    }

    private void send(double kmh) {
        var result = phone.execute("phone", "token", List.of(position(phoneAlong, phoneSide, kmh, null)), 80);
        if (result.question()) {
            questions++;
            answer.execute("phone", "token", phoneSide == 0);
        }
    }

    double metresAtTheEnd() {
        return shown == null ? 0 : position(truck, 0, 0.0, null).metresTo(shown.lat(), shown.lon());
    }

    double minutesInAnotherPlace() {
        return wrongSteps * STEP_SECONDS / 60.0;
    }

    int questions() {
        return questions;
    }

    private Position position(double along, double side, double kmh, Boolean ignition) {
        return new Position("111", along / METRES_PER_DEGREE, side / METRES_PER_DEGREE, clock.instant(), kmh, 0.0,
                ignition);
    }

    private final class StoryClock extends Clock {
        @Override
        public Instant instant() {
            return START.plusSeconds(second);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
