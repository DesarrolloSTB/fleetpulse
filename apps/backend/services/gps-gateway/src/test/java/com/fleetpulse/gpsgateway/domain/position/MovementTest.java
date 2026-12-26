package com.fleetpulse.gpsgateway.domain.position;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** A phone sends a position every 10 seconds. One metre is about 0.000009 degrees. */
class MovementTest {
    private static final Instant START = Instant.parse("2026-12-26T12:00:00Z");
    private static final double METRE = 0.000009;

    @Test
    void calculatesTheSpeedThatThePhoneDoesNotSend() {
        Movement movement = Movement.first(at(0, 0, null));
        assertThat(movement.speedTo(at(10, 125, null))).isCloseTo(45, within(0.5));
        assertThat(movement.next(at(10, 125, null)).moving()).isTrue();
    }

    @Test
    void theDriftOfAParkedPhoneIsNotMovement() {
        Movement movement = Movement.first(at(0, 0, null));
        for (int second = 10; second <= 600; second += 10) {
            Position drift = at(second, second % 20 == 0 ? 15 : -4, null);
            assertThat(movement.speedTo(drift)).isZero();
            movement = movement.next(drift);
            assertThat(movement.moving()).isFalse();
        }
        assertThat(movement.since()).isEqualTo(START);
    }

    @Test
    void aBadSignalNeedsALongerStep() {
        Movement movement = Movement.first(at(0, 0, null));
        assertThat(movement.next(accurate(10, 60, 50)).moving()).isFalse();
        assertThat(movement.next(accurate(10, 60, 10)).moving()).isTrue();
    }

    @Test
    void aPhoneThatSaysItIsStillDoesNotMove() {
        assertThat(Movement.first(at(0, 0, 0.0)).next(at(10, 40, 0.3)).moving()).isFalse();
    }

    /** FTW-313: this night must not wake up the owner of a watched truck. */
    @Test
    void theDriftOfATruckWithTheEngineOffIsNotMovement() {
        Movement movement = Movement.first(engineOff(0, 0, 0.0));
        for (int minute = 5; minute <= 480; minute += 5) {
            movement = movement.next(engineOff(minute * 60, minute % 10 == 0 ? 70 : -25, 4.0));
            assertThat(movement.moving()).isFalse();
        }
    }

    @Test
    void aTruckOnATowTruckMovesWithTheEngineOff() {
        Movement parked = Movement.first(engineOff(0, 0, 0.0)).next(engineOff(300, 5, 0.0));
        Movement towed = parked.next(engineOff(310, 60, 20.0)).next(engineOff(320, 115, 20.0));
        assertThat(towed.moving()).isTrue();
        assertThat(towed.next(engineOff(330, 170, 20.0)).moving()).isTrue();
    }

    @Test
    void aJumpGivesNoSpeedAndNoMovement() {
        Movement movement = Movement.first(at(0, 0, null));
        assertThat(movement.speedTo(at(10, 2_000, null))).isNull();
        assertThat(movement.next(at(10, 2_000, null))).isEqualTo(movement);
    }

    @Test
    void movesStopsAndMovesAgain() {
        Movement movement = Movement.first(at(0, 0, 40.0)).next(at(10, 120, 40.0));
        assertThat(movement.moving()).isTrue();
        // A stop of 5 minutes: after one minute it is no longer a short wait.
        movement = movement.next(at(60, 122, 0.0));
        assertThat(movement.moving()).isTrue();
        movement = movement.next(at(70, 121, 0.0)).next(at(310, 123, 0.0));
        assertThat(movement.moving()).isFalse();
        assertThat(movement.since()).isEqualTo(START.plusSeconds(10));
        movement = movement.next(at(320, 220, 35.0)).next(at(330, 340, 40.0));
        assertThat(movement.moving()).isTrue();
        assertThat(movement.since()).isEqualTo(START.plusSeconds(310));
    }

    @Test
    void theSpeedAfterAStopDoesNotCountTheTimeOfTheStop() {
        Movement stopped = Movement.first(at(0, 0, null)).next(at(600, 3, null));
        assertThat(stopped.speedTo(at(610, 100, null))).isCloseTo(36, within(0.5));
    }

    @Test
    void theSmallStepsOfASlowVehicleAddUp() {
        Movement slow = Movement.first(at(0, 0, 10.0)).next(at(10, 14, null));
        assertThat(slow.speedTo(at(20, 28, null))).isCloseTo(5, within(0.2));
    }

    @Test
    void appearsStillInAnotherPlaceAfterATimeWithoutSignal() {
        Movement movement = Movement.first(at(0, 0, 0.0)).next(at(3_600, 9_000, 0.0));
        assertThat(movement.moving()).isFalse();
        assertThat(movement.since()).isEqualTo(START.plusSeconds(3_600));
    }

    @Test
    void aLongTimeWithoutSignalIsNotMovement() {
        Movement moving = Movement.first(at(0, 0, 40.0)).next(at(10, 120, 40.0));
        assertThat(moving.next(at(200, 2_000, 40.0)).since()).isEqualTo(START);
        Movement back = moving.next(at(14_400, 9_000, 40.0));
        assertThat(back.moving()).isTrue();
        assertThat(back.since()).isEqualTo(START.plusSeconds(14_400));
        assertThat(moving.next(at(14_400, 9_000, 0.0)).moving()).isFalse();
    }

    @Test
    void ignoresALatePosition() {
        Movement movement = Movement.first(at(60, 0, null));
        assertThat(movement.next(at(10, 500, null))).isEqualTo(movement);
        assertThat(movement.speedTo(at(10, 500, null))).isNull();
    }

    private static Position at(int second, double metres, @Nullable Double speed) {
        return new Position("222", metres * METRE, -78.5, START.plusSeconds(second), speed, null, null);
    }

    private static Position engineOff(int second, double metres, double speed) {
        return new Position("222", metres * METRE, -78.5, START.plusSeconds(second), speed, null, false);
    }

    private static Position accurate(int second, double metres, double accuracy) {
        return new Position("222", metres * METRE, -78.5, START.plusSeconds(second), null, null, null, null, accuracy);
    }
}
