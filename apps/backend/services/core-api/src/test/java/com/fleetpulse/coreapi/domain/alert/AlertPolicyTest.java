package com.fleetpulse.coreapi.domain.alert;

import static com.fleetpulse.coreapi.domain.alert.AlertPolicy.Action.CLOSE;
import static com.fleetpulse.coreapi.domain.alert.AlertPolicy.Action.KEEP;
import static com.fleetpulse.coreapi.domain.alert.AlertPolicy.Action.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.Movement;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AlertPolicyTest {
    private static final Instant NOW = Instant.parse("2026-12-21T12:00:00Z");
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final LiveState PARKED = live(VehicleStatus.PARKED, false, false);
    private static final LiveState DRIVEN = live(VehicleStatus.ONLINE, true, true);
    /** On a tow truck. */
    private static final LiveState TOWED = live(VehicleStatus.ONLINE, false, true);
    private final AlertPolicy policy = new AlertPolicy();

    @Test
    void noSignalWaitsFiveMinutesAndIgnoresParkedAndStopped() {
        assertThat(decision(false, false, null)
                .changes().get(AlertType.NO_SIGNAL).action()).isEqualTo(KEEP);
        assertThat(change(state(4, null, VehicleStatus.NO_SIGNAL), AlertType.NO_SIGNAL, false).action()).isEqualTo(KEEP);
        var opened = change(state(5, null, VehicleStatus.NO_SIGNAL), AlertType.NO_SIGNAL, false);
        assertThat(opened.action()).isEqualTo(OPEN);
        assertThat(opened.value()).isEqualTo("No signal for 5 minutes");
        assertThat(opened.startedAt()).isEqualTo(NOW);
        assertThat(change(state(10, null, VehicleStatus.PARKED), AlertType.NO_SIGNAL, false).action()).isEqualTo(KEEP);
        assertThat(change(state(10, null, VehicleStatus.TRACKING_STOPPED), AlertType.NO_SIGNAL, false).action()).isEqualTo(KEEP);
    }

    @Test
    void enginePacketCountsAsSignalWhenThePositionIsOld() {
        var idling = new LiveState(0, 0, 0.0, null, true, NOW.minusSeconds(3600), false, VehicleStatus.NO_SIGNAL,
                null, NOW.minusSeconds(60), null, null, null, null, null);
        assertThat(change(idling, AlertType.NO_SIGNAL, false).action()).isEqualTo(KEEP);
    }

    @Test
    void speedUsesLimitAndMissingSpeedKeepsOpenAlert() {
        assertThat(change(state(0, 75.0, VehicleStatus.ONLINE), AlertType.OVER_SPEED, false, 70).action()).isEqualTo(OPEN);
        assertThat(change(state(0, 75.0, VehicleStatus.ONLINE), AlertType.OVER_SPEED, false, 90).action()).isEqualTo(KEEP);
        assertThat(change(state(0, 70.0, VehicleStatus.ONLINE), AlertType.OVER_SPEED, true, 70).action()).isEqualTo(CLOSE);
        assertThat(change(state(0, null, VehicleStatus.ONLINE), AlertType.OVER_SPEED, true, 70).action()).isEqualTo(KEEP);
        assertThat(change(state(5, 75.0, VehicleStatus.NO_SIGNAL), AlertType.OVER_SPEED, true, 70).action())
                .isEqualTo(KEEP);
    }

    @Test
    void theWatchStartsWhenTheVehicleIsParked() {
        assertThat(decision(true, false, PARKED).armed()).isTrue();
        assertThat(decision(true, false, live(VehicleStatus.NO_SIGNAL, false, false)).armed()).isTrue();
        assertThat(decision(true, false, DRIVEN).armed()).isFalse();
        assertThat(decision(true, false, TOWED).armed()).isFalse();
        assertThat(decision(true, true, DRIVEN).armed()).isTrue();
        assertThat(decision(false, true, PARKED).armed()).isFalse();
    }

    @Test
    void aWatchedVehicleOpensOneAlertWithTheEngineAndOneOnATowTruck() {
        assertThat(watched(true, DRIVEN)).containsExactly(OPEN, KEEP);
        assertThat(watched(true, TOWED)).containsExactly(KEEP, OPEN);
        assertThat(watched(true, PARKED)).containsExactly(KEEP, KEEP);
        assertThat(watched(false, DRIVEN)).containsExactly(KEEP, KEEP);
        assertThat(watched(false, TOWED)).containsExactly(KEEP, KEEP);
    }

    /** The driver walks with the phone that covers a GPS without signal. */
    @Test
    void aPhoneThatMovesOpensNothing() {
        assertThat(watched(true, live(VehicleStatus.ONLINE, null, true))).containsExactly(KEEP, KEEP);
    }

    @Test
    void theAlertsStayOpenUntilWatchIsOff() {
        var open = Set.of(AlertType.ENGINE_ON, AlertType.MOVED);
        for (LiveState live : new LiveState[] {TOWED, DRIVEN, PARKED, null}) {
            assertThat(actions(policy.evaluate(vehicle(true, true, open), live, NOW))).containsExactly(KEEP, KEEP);
            assertThat(actions(policy.evaluate(vehicle(false, false, open), live, NOW))).containsExactly(CLOSE, CLOSE);
        }
    }

    private List<AlertPolicy.Action> watched(boolean armed, LiveState live) {
        return actions(policy.evaluate(vehicle(true, armed, Set.of()), live, NOW));
    }

    private static List<AlertPolicy.Action> actions(AlertPolicy.Decision decision) {
        return List.of(decision.changes().get(AlertType.ENGINE_ON).action(), decision.changes().get(AlertType.MOVED).action());
    }

    private static MonitoredVehicle vehicle(boolean watch, boolean armed, Set<AlertType> open) {
        return new MonitoredVehicle(VEHICLE, VEHICLE, watch, armed, 70, open, null);
    }

    private static LiveState live(VehicleStatus status, Boolean ignition, boolean moving) {
        return new LiveState(0, 0, null, null, ignition, NOW, false, status, null, NOW, null, null, null, null,
                new Movement(moving, NOW));
    }

    private AlertPolicy.Change change(LiveState live, AlertType type, boolean open) {
        return change(live, type, open, 70);
    }

    private AlertPolicy.Change change(LiveState live, AlertType type, boolean open, int limit) {
        return decision(true, false, live, open, limit).changes().get(type);
    }

    private AlertPolicy.Decision decision(boolean watch, boolean armed, LiveState live) {
        return decision(watch, armed, live, false, 70);
    }

    private AlertPolicy.Decision decision(boolean watch, boolean armed, LiveState live, boolean open, int limit) {
        return policy.evaluate(new MonitoredVehicle(VEHICLE, VEHICLE, watch, armed, limit,
                open ? Set.of(AlertType.OVER_SPEED) : Set.of(), null), live, NOW);
    }

    private LiveState state(long minutesOld, Double speed, VehicleStatus status) {
        return state(minutesOld, speed, status, null);
    }

    private LiveState state(long minutesOld, Double speed, VehicleStatus status, Boolean ignition) {
        Instant at = NOW.minusSeconds(minutesOld * 60);
        return new LiveState(0, 0, speed, null, ignition, at, false, status, null, at, null, null, null, null, null);
    }
}
