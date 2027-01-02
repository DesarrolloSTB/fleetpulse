package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.ZonesApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Zone;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ZoneHours;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ZoneInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ZoneNotice;
import com.fleetpulse.coreapi.application.usecase.ManageZonesUseCase;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice.Hours;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice.When;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ZonesController implements ZonesApi {
    private final ManageZonesUseCase zones;

    ZonesController(ManageZonesUseCase zones) {
        this.zones = zones;
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<List<Zone>> listZones() {
        return ResponseEntity.ok(zones.list(CurrentUser.subject()).stream().map(ZonesController::toModel).toList());
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Zone> createZone(ZoneInput input) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toModel(zones.create(CurrentUser.subject(), toDraft(input))));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Zone> updateZone(UUID zoneId, ZoneInput input) {
        return ResponseEntity.ok(toModel(zones.update(CurrentUser.subject(), zoneId, toDraft(input))));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> deleteZone(UUID zoneId) {
        zones.delete(CurrentUser.subject(), zoneId);
        return ResponseEntity.noContent().build();
    }

    private static ManageZonesUseCase.Draft toDraft(ZoneInput input) {
        ZoneNotice notice = input.getNotice();
        ZoneHours hours = notice == null ? null : notice.getHours();
        return new ManageZonesUseCase.Draft(input.getName().strip(), input.getLat().doubleValue(),
                input.getLon().doubleValue(), input.getRadius(), notice == null ? null
                : new com.fleetpulse.coreapi.domain.zone.ZoneNotice(When.valueOf(notice.getWhen().name()), hours == null
                        ? null : new Hours(LocalTime.parse(hours.getFrom()), LocalTime.parse(hours.getUntil()))));
    }

    private static Zone toModel(com.fleetpulse.coreapi.domain.zone.Zone zone) {
        return new Zone(zone.name(), BigDecimal.valueOf(zone.lat()), BigDecimal.valueOf(zone.lon()),
                zone.radius(), zone.id()).notice(toModel(zone.notice()));
    }

    private static @Nullable ZoneNotice toModel(com.fleetpulse.coreapi.domain.zone.@Nullable ZoneNotice notice) {
        return notice == null ? null : new ZoneNotice(ZoneNotice.WhenEnum.valueOf(notice.when().name()))
                .hours(notice.hours() == null ? null
                        : new ZoneHours(notice.hours().from().toString(), notice.hours().until().toString()));
    }
}
