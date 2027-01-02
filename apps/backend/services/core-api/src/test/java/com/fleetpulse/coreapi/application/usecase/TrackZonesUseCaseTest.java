package com.fleetpulse.coreapi.application.usecase;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.ZoneVisitPort;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.domain.zone.TrackedVehicle;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice;
import com.fleetpulse.coreapi.domain.zone.ZoneVisit;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TrackZonesUseCaseTest {
    private static final Instant NOW = Instant.parse("2027-01-02T12:00:00Z");
    private static final Instant FIRST = NOW.minusSeconds(60);
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final UUID ZONE_ID = UUID.randomUUID();
    private final ZoneVisitPort visits = mock(ZoneVisitPort.class);
    private final LiveStatePort liveStates = mock(LiveStatePort.class);
    private final AlertPort alerts = mock(AlertPort.class);
    private final TrackZonesUseCase tracker =
            new TrackZonesUseCase(visits, liveStates, alerts, Clock.fixed(NOW, ZoneOffset.UTC));
    private final Zone zone = zone(new ZoneNotice(ZoneNotice.When.BOTH, null));
    private final TrackedVehicle vehicle = new TrackedVehicle(VEHICLE, ACCOUNT);

    @Test
    void enteringNotifiesAtTheFirstPositionTime() {
        var visit = new ZoneVisit(ZONE_ID, VEHICLE, FIRST, false);
        prepare(List.of(zone), List.of(vehicle), List.of(visit));
        when(visits.confirm(visit)).thenReturn(true);
        tracker.execute();
        verify(alerts).note(ACCOUNT, VEHICLE, AlertType.ZONE_ENTERED, "Depot", FIRST, point(0, NOW));
    }

    @Test
    void leavingNotifiesAtTheLeavingPositionTime() {
        var visit = new ZoneVisit(ZONE_ID, VEHICLE, FIRST, true);
        prepare(List.of(zone), List.of(vehicle), List.of(visit));
        when(liveStates.findLiveState(VEHICLE, NOW)).thenReturn(Optional.of(point(0.002, NOW)));
        when(visits.close(visit, NOW)).thenReturn(true);
        tracker.execute();
        verify(alerts).note(ACCOUNT, VEHICLE, AlertType.ZONE_LEFT, "Depot", NOW, point(0.002, NOW));
    }

    @Test
    void aReplicaThatDidNotChangeTheVisitDoesNotTell() {
        var visit = new ZoneVisit(ZONE_ID, VEHICLE, FIRST, false);
        var confirmed = new ZoneVisit(ZONE_ID, VEHICLE, FIRST, true);
        prepare(List.of(zone), List.of(vehicle), List.of(visit));
        when(visits.findOpen()).thenReturn(List.of(visit), List.of(confirmed));
        when(liveStates.findLiveState(VEHICLE, NOW)).thenReturn(Optional.of(point(0, NOW)), Optional.of(point(0.002, NOW)));
        tracker.execute();
        tracker.execute();
        verify(visits).confirm(visit);
        verify(visits).close(confirmed, NOW);
        verifyNoInteractions(alerts);
    }

    @Test
    void aLatePositionSavesTheConfirmationWithoutTelling() {
        var visit = new ZoneVisit(ZONE_ID, VEHICLE, NOW.minusSeconds(600), false);
        prepare(List.of(zone), List.of(vehicle), List.of(visit));
        when(liveStates.findLiveState(VEHICLE, NOW)).thenReturn(Optional.of(point(0, NOW.minusSeconds(360))));
        when(visits.confirm(visit)).thenReturn(true);
        tracker.execute();
        verify(visits).confirm(visit);
        verifyNoInteractions(alerts);
    }

    @Test
    void aZoneWithoutNoticeDoesNotTell() {
        var visit = new ZoneVisit(ZONE_ID, VEHICLE, FIRST, false);
        prepare(List.of(zone(null)), List.of(vehicle), List.of(visit));
        when(visits.confirm(visit)).thenReturn(true);
        tracker.execute();
        verify(visits).confirm(visit);
        verifyNoInteractions(alerts);
    }

    @Test
    void anAlreadyInsideVehicleOpensAConfirmedVisitSilently() {
        var placedNow = new Zone(ZONE_ID, ACCOUNT, "Depot", 0, 0, 100, zone.notice(), NOW);
        prepare(List.of(placedNow), List.of(vehicle), List.of());
        tracker.execute();
        verify(visits).open(new ZoneVisit(ZONE_ID, VEHICLE, NOW, true));
        verifyNoInteractions(alerts);
    }

    @Test
    void aVehicleOfAnotherAccountIsNotComparedWithTheZone() {
        var other = new TrackedVehicle(VEHICLE, UUID.randomUUID());
        prepare(List.of(zone), List.of(other), List.of());
        tracker.execute();
        verify(visits, never()).open(any());
    }

    @Test
    void aBrokenLiveStateDoesNotStopTheNextVehicle() {
        var other = new TrackedVehicle(UUID.randomUUID(), ACCOUNT);
        var visit = new ZoneVisit(ZONE_ID, other.id(), FIRST, false);
        prepare(List.of(zone), List.of(vehicle, other), List.of(visit));
        doThrow(new IllegalStateException()).when(liveStates).findLiveState(VEHICLE, NOW);
        when(visits.confirm(visit)).thenReturn(true);
        tracker.execute();
        verify(alerts).note(ACCOUNT, other.id(), AlertType.ZONE_ENTERED, "Depot", FIRST, point(0, NOW));
    }

    @Test
    void withoutZonesLiveStatesAreNotRead() {
        when(visits.findZones()).thenReturn(List.of());
        tracker.execute();
        verifyNoInteractions(liveStates);
        verify(visits, never()).findVehicles();
    }

    private void prepare(List<Zone> zones, List<TrackedVehicle> vehicles, List<ZoneVisit> open) {
        when(visits.findZones()).thenReturn(zones);
        when(visits.findVehicles()).thenReturn(vehicles);
        when(visits.findOpen()).thenReturn(open);
        when(liveStates.findLiveState(any(), eq(NOW))).thenReturn(Optional.of(point(0, NOW)));
    }

    private static Zone zone(ZoneNotice notice) {
        return new Zone(ZONE_ID, ACCOUNT, "Depot", 0, 0, 100, notice, FIRST.minusSeconds(1));
    }

    private static LiveState point(double lat, Instant at) {
        return new LiveState(lat, 0, null, null, null, at, true, VehicleStatus.ONLINE, null, at, null, null, null, null, null);
    }
}
