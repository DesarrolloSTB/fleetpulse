package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.VehiclesApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Alert;
import com.fleetpulse.coreapi.adapters.in.web.api.model.LinkVehiclePhone201Response;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Position;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ShareLink;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ShareLinkInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SosAttendInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SosInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Vehicle;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleDailyStats;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleState;
import com.fleetpulse.coreapi.application.usecase.ArchiveVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.ArchiveVehicleUseCase.VehicleHasTripsException;
import com.fleetpulse.coreapi.application.usecase.AttendSosUseCase;
import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase;
import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase.HistoryRejected;
import com.fleetpulse.coreapi.application.usecase.GetVehicleStatsUseCase;
import com.fleetpulse.coreapi.application.usecase.GetVehicleStatsUseCase.StatsRejected;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleUpdateInput;
import com.fleetpulse.coreapi.application.usecase.LinkVehiclePhoneUseCase;
import com.fleetpulse.coreapi.application.usecase.ListVisibleVehiclesUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase.ShareLinkRejected;
import com.fleetpulse.coreapi.application.usecase.RegisterVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.SendSosUseCase;
import com.fleetpulse.coreapi.application.usecase.SosRejectedException;
import com.fleetpulse.coreapi.application.usecase.UnlinkVehiclePhoneUseCase;
import com.fleetpulse.coreapi.application.usecase.UpdateVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.math.BigDecimal;
import java.net.URI;
import java.security.Principal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Vehicles of the contract: list (FTW-43), register (FTW-116), and update (FTW-192). */
@RestController
class VehiclesController implements VehiclesApi {

    private static final Logger log = LoggerFactory.getLogger(VehiclesController.class);

    private final ListVisibleVehiclesUseCase listVisibleVehicles;
    private final RegisterVehicleUseCase registerVehicle;
    private final UpdateVehicleUseCase updateVehicle;
    private final ArchiveVehicleUseCase archiveVehicle;
    private final ManageVehicleShareLinksUseCase shareLinks;

    private final LinkVehiclePhoneUseCase phones;
    private final UnlinkVehiclePhoneUseCase phoneUnlinks;
    private final GetVehicleHistoryUseCase history;
    private final GetVehicleStatsUseCase stats;
    private final SendSosUseCase sendSos;
    private final AttendSosUseCase attendSos;

    VehiclesController(
            ListVisibleVehiclesUseCase listVisibleVehicles,
            RegisterVehicleUseCase registerVehicle,
            UpdateVehicleUseCase updateVehicle,
            ArchiveVehicleUseCase archiveVehicle,
            ManageVehicleShareLinksUseCase shareLinks,
            LinkVehiclePhoneUseCase phones,
            UnlinkVehiclePhoneUseCase phoneUnlinks,
            GetVehicleHistoryUseCase history,
            GetVehicleStatsUseCase stats,
            SendSosUseCase sendSos,
            AttendSosUseCase attendSos) {
        this.listVisibleVehicles = listVisibleVehicles;
        this.registerVehicle = registerVehicle;
        this.updateVehicle = updateVehicle;
        this.archiveVehicle = archiveVehicle;
        this.shareLinks = shareLinks;
        this.phones = phones;
        this.phoneUnlinks = phoneUnlinks;
        this.history = history;
        this.stats = stats;
        this.sendSos = sendSos;
        this.attendSos = attendSos;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER')")
    public ResponseEntity<List<Position>> getVehicleHistory(UUID vehicleId, OffsetDateTime from, OffsetDateTime to) {
        var points = history.execute(CurrentUser.subject(), vehicleId, from.toInstant(), to.toInstant());
        return ResponseEntity.ok(points.stream().map(p -> new Position(p.lat(), p.lon(),
                p.recordedAt().atOffset(ZoneOffset.UTC)).speed(p.speed()).heading(p.heading())).toList());
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER')")
    public ResponseEntity<List<VehicleDailyStats>> getVehicleStats(UUID vehicleId, LocalDate from, LocalDate to) {
        var daily = stats.execute(CurrentUser.subject(), vehicleId, from, to);
        return ResponseEntity.ok(daily.stream().map(d -> new VehicleDailyStats(
                d.date(),
                BigDecimal.valueOf(d.distanceKm()),
                BigDecimal.valueOf(d.movingMinutes()),
                BigDecimal.valueOf(d.maxSpeedKmh()),
                d.alertCount())).toList());
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> statsRejected(StatsRejected error) {
        String code = error.reason.name();
        return switch (error.reason) {
            case INVALID_STATS_RANGE -> invalidStatsRange();
            case VEHICLE_NOT_FOUND -> vehicleNotFound();
            case NO_ACCOUNT, STATS_FORBIDDEN -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ErrorResponse(code, "You cannot read these stats"));
        };
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> missingBound(MissingServletRequestParameterException error) throws Exception {
        if (!List.of("from", "to").contains(error.getParameterName())) throw error;
        return "LocalDate".equals(error.getParameterType()) ? invalidStatsRange() : invalidRange();
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> malformedBound(MethodArgumentTypeMismatchException error) {
        if (!List.of("from", "to").contains(error.getName())) throw error;
        return error.getRequiredType() == LocalDate.class ? invalidStatsRange() : invalidRange();
    }

    private ResponseEntity<ErrorResponse> invalidStatsRange() {
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_STATS_RANGE", "Invalid stats range"));
    }

    private ResponseEntity<ErrorResponse> invalidRange() {
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_HISTORY_RANGE", "Invalid history range"));
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> historyRejected(HistoryRejected error) {
        String code = error.reason.name();
        return switch (error.reason) {
            case INVALID_HISTORY_RANGE -> invalidRange();
            case HISTORY_RANGE_TOO_LARGE -> ResponseEntity.badRequest().body(new ErrorResponse(code, "Split the interval"));
            case VEHICLE_NOT_FOUND -> vehicleNotFound();
            case NO_ACCOUNT, HISTORY_FORBIDDEN, HISTORY_OUTSIDE_PLAN -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ErrorResponse(code, "You cannot read this history"));
        };
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<List<Vehicle>> listVehicles(VehicleState state) {
        var domainState = state == null
                ? com.fleetpulse.coreapi.domain.vehicle.VehicleState.ACTIVE
                : com.fleetpulse.coreapi.domain.vehicle.VehicleState.valueOf(state.getValue());
        if (domainState == com.fleetpulse.coreapi.domain.vehicle.VehicleState.ARCHIVED && !isAdmin()) {
            throw new AccessDeniedException("Only account admins can list archived vehicles");
        }
        return ResponseEntity.ok(listVisibleVehicles.execute(CurrentUser.subject(), domainState).stream()
                .map(VehicleMapper::toVehicle)
                .toList());
    }

    private static boolean isAdmin() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ACCOUNT_ADMIN".equals(a.getAuthority()));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> archiveVehicle(UUID vehicleId) {
        String subject = CurrentUser.subject();
        archiveVehicle.archive(subject, vehicleId);
        log.info("Vehicle archived user={} vehicle={}", subject, vehicleId);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Vehicle> restoreVehicle(UUID vehicleId) {
        String subject = CurrentUser.subject();
        var restored = archiveVehicle.restore(subject, vehicleId);
        log.info("Vehicle restored user={} vehicle={}", subject, vehicleId);
        return ResponseEntity.ok(VehicleMapper.toVehicle(new VehicleWithLiveState(restored, null)));
    }

    @ExceptionHandler(VehicleHasTripsException.class)
    ResponseEntity<ErrorResponse> vehicleHasTrips(VehicleHasTripsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse("VEHICLE_HAS_TRIPS", "Archive is blocked while the vehicle has active or planned trips"));
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Vehicle> getVehicle(UUID vehicleId) {
        return listVisibleVehicles.findById(CurrentUser.subject(), vehicleId)
                .map(VehicleMapper::toVehicle)
                .map(ResponseEntity::ok)
                .orElseThrow(VehicleNotFoundException::new);
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Vehicle> createVehicle(VehicleInput vehicleInput) {
        String subject = CurrentUser.subject();
        var saved = registerVehicle.register(subject, VehicleMapper.toNewVehicle(vehicleInput));
        log.info("Vehicle registered user={} vehicle={}", subject, saved.id());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(VehicleMapper.toVehicle(new VehicleWithLiveState(saved, null)));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Vehicle> updateVehicle(UUID vehicleId, VehicleUpdateInput vehicleInput) {
        String subject = CurrentUser.subject();
        var updated = updateVehicle.update(subject, vehicleId, VehicleMapper.toUpdatedVehicle(vehicleInput));
        log.info("Vehicle updated user={} vehicle={}", subject, updated.id());
        return ResponseEntity.ok(VehicleMapper.toVehicle(new VehicleWithLiveState(updated, null)));
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> rejected(VehicleRegistrationRejected rejection, Principal user) {
        log.info("Vehicle rejected user={} reason={}", user.getName(), rejection.reason());
        return switch (rejection.reason()) {
            case NO_ACCOUNT -> error(HttpStatus.FORBIDDEN, rejection, "Your user has no account");
            case VEHICLE_NOT_FOUND -> error(HttpStatus.NOT_FOUND, rejection, "Vehicle not found");
            case UNKNOWN_USER -> error(HttpStatus.BAD_REQUEST, rejection,
                    "The driver or owner is not a user of this account");
            case ONE_VEHICLE_PER_DRIVER -> error(HttpStatus.BAD_REQUEST, rejection,
                    "A driver can have only one vehicle at a time");
            case PLAN_LIMIT_REACHED -> error(HttpStatus.PAYMENT_REQUIRED, rejection,
                    "No paid slot left for another vehicle; change the plan or increase paid vehicles");
            case PLATE_TAKEN -> error(HttpStatus.CONFLICT, rejection, "The plate is already registered");
            case IMEI_TAKEN -> error(HttpStatus.CONFLICT, rejection, "The IMEI is already registered");
            case WATCH_NEEDS_GPS -> error(HttpStatus.BAD_REQUEST, rejection, "Watch requires a GT06 device");
        };
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<LinkVehiclePhone201Response> linkVehiclePhone(UUID vehicleId) {
        var credential = phones.link(CurrentUser.subject(), vehicleId).orElseThrow(VehicleNotFoundException::new);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(new LinkVehiclePhone201Response(credential.deviceId(), credential.trackerToken()));
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Void> unlinkVehiclePhone(UUID vehicleId) {
        String subject = CurrentUser.subject();
        if (!phoneUnlinks.unlink(subject, vehicleId)) {
            throw new VehicleNotFoundException();
        }
        log.info("Phone unlinked user={} vehicle={}", subject, vehicleId);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<List<ShareLink>> listVehicleShareLinks(UUID vehicleId) {
        List<ShareLink> links = shareLinks.list(CurrentUser.subject(), vehicleId).stream()
                .map(VehiclesController::toShareLink)
                .toList();
        return ResponseEntity.ok(links);
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<ShareLink> createVehicleShareLink(UUID vehicleId, ShareLinkInput shareLinkInput) {
        String subject = CurrentUser.subject();
        VehicleShareLink created = shareLinks.create(subject, vehicleId, shareLinkInput.getExpiresAt().toInstant());
        log.info("Share link created user={} vehicle={} link={}", subject, vehicleId, created.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(toShareLink(created));
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Void> revokeVehicleShareLink(UUID vehicleId, UUID linkId) {
        String subject = CurrentUser.subject();
        shareLinks.revoke(subject, vehicleId, linkId);
        log.info("Share link revoked user={} vehicle={} link={}", subject, vehicleId, linkId);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(ShareLinkRejected.class)
    ResponseEntity<ErrorResponse> shareLinkRejected(ShareLinkRejected rejection) {
        String code = rejection.reason().name();
        return switch (rejection.reason()) {
            case NO_ACCOUNT, SHARE_LINKS_NOT_ALLOWED, ACCOUNT_READ_ONLY ->
                ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse(code, "You are not allowed to manage share links"));
            case VEHICLE_NOT_FOUND, LINK_NOT_FOUND ->
                ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse(code, "Resource not found"));
            case INVALID_EXPIRY ->
                ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(new ErrorResponse(code, "expiresAt must be in the future"));
        };
    }

    private static ShareLink toShareLink(VehicleShareLink link) {
        return new ShareLink()
                .id(link.id())
                .token(link.token())
                .kind(ShareLink.KindEnum.fromValue(link.kind()))
                .url(URI.create("/track/" + link.token()))
                .expiresAt(link.expiresAt().atOffset(ZoneOffset.UTC))
                .revoked(link.revoked());
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Alert> sendSos(UUID vehicleId, SosInput sosInput) {
        String subject = CurrentUser.subject();
        var result = sendSos.send(subject, vehicleId, SosMapper.toCommand(sosInput));
        log.info("SOS {} user={} vehicle={} alert={}",
                result.created() ? "opened" : "replayed", subject, vehicleId, result.alert().id());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(SosMapper.toAlert(result.alert()));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Alert> attendSos(UUID alertId, SosAttendInput sosAttendInput) {
        String subject = CurrentUser.subject();
        var attended = attendSos.attend(subject, alertId, sosAttendInput.getNote());
        log.info("SOS attended admin={} alert={}", subject, alertId);
        return ResponseEntity.ok(SosMapper.toAlert(attended));
    }

    @ExceptionHandler(SosRejectedException.class)
    ResponseEntity<ErrorResponse> sosRejected(SosRejectedException rejection) {
        return SosMapper.toErrorResponse(rejection);
    }

    @ExceptionHandler(VehicleNotFoundException.class)
    ResponseEntity<ErrorResponse> vehicleNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("VEHICLE_NOT_FOUND", "Vehicle not found"));
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, VehicleRegistrationRejected rejection,
                                                       String message) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(rejection.reason().name(), message, rejection.details()));
    }

    private static final class VehicleNotFoundException extends RuntimeException {
    }
}
