package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.INVALID_POSITION;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.SOS_NOT_ALLOWED;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.VEHICLE_NOT_FOUND;

import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.SosNoticePort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.SavedSos;
import com.fleetpulse.coreapi.domain.sos.SendSosCommand;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import com.fleetpulse.coreapi.domain.sos.VehicleSosContext;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Raises an SOS alert for a vehicle (FTW-186). */
public class SendSosUseCase {
    private static final System.Logger LOG = System.getLogger(SendSosUseCase.class.getName());
    private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);

    private final SosRepositoryPort sosRepo;
    private final SosNoticePort sosNotices;
    private final LiveStatePort liveState;
    private final AlertPublisherPort alertPublisher;
    private final Clock clock;

    public SendSosUseCase(SosRepositoryPort sosRepo, SosNoticePort sosNotices, LiveStatePort liveState,
                          AlertPublisherPort alertPublisher, Clock clock) {
        this.sosRepo = sosRepo;
        this.sosNotices = sosNotices;
        this.liveState = liveState;
        this.alertPublisher = alertPublisher;
        this.clock = clock;
    }

    public record Result(SosAlert alert, boolean created) {
    }

    public Result send(String subject, UUID vehicleId, SendSosCommand command) {
        VehicleSosContext context = sosRepo.findVehicleContext(subject, vehicleId)
                .orElseThrow(() -> new SosRejectedException(VEHICLE_NOT_FOUND));
        if (!canSendSos(context)) {
            throw new SosRejectedException(SOS_NOT_ALLOWED);
        }
        validatePosition(command);

        Instant receivedAt = clock.instant();
        SavedSos saved = findOrCreate(context, vehicleId, command, receivedAt);
        deliverPendingNotifications(context, saved, receivedAt);
        return new Result(saved.alert(), saved.created());
    }

    private SavedSos findOrCreate(VehicleSosContext context, UUID vehicleId,
                                  SendSosCommand command, Instant receivedAt) {
        if (command.clientId() != null) {
            Optional<SavedSos> existing = sosRepo.findByClientId(vehicleId, command.clientId());
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        Instant sentAt = (command.sentAt() == null || command.sentAt().isAfter(receivedAt.plus(MAX_CLOCK_SKEW)))
                ? receivedAt
                : command.sentAt();
        if (command.lat() != null) {
            return sosRepo.saveSos(context.accountId(), vehicleId, command.clientId(),
                    command.lat(), command.lon(), sentAt, sentAt, receivedAt);
        }
        // Without a position the SOS is still saved: positionAt tells how old the last known one is.
        LiveState live = lastKnownState(vehicleId, receivedAt);
        return sosRepo.saveSos(context.accountId(), vehicleId, command.clientId(),
                live == null ? null : live.lat(), live == null ? null : live.lon(),
                live == null ? null : live.recordedAt(), sentAt, receivedAt);
    }

    private @Nullable LiveState lastKnownState(UUID vehicleId, Instant now) {
        try {
            return liveState.findLiveState(vehicleId, now).orElse(null);
        } catch (RuntimeException ex) {
            LOG.log(System.Logger.Level.WARNING,
                    "SOS without position, live state unavailable vehicle=" + vehicleId
                            + " cause=" + ex.getClass().getSimpleName());
            return null;
        }
    }

    /** Opens the SOS that came through gps-gateway, and delivers each pending alert or contact email. */
    public int publishPendingAlerts(int limit) {
        int opened = sosRepo.openWaitingSos(limit);
        if (opened > 0) {
            LOG.log(System.Logger.Level.INFO, "Opened waiting SOS count=" + opened);
        }
        int delivered = 0;
        for (SosAlert alert : sosNotices.findUndeliveredOpenSos(limit)) {
            if (publishAlert(alert, clock.instant())) {
                delivered++;
            }
        }
        Instant at = clock.instant();
        for (UUID alertId : sosNotices.findUnnotifiedOpenPersonalSos(limit)) {
            notifyEmergencyContact(alertId, null, at);
        }
        return delivered;
    }

    private void deliverPendingNotifications(VehicleSosContext context, SavedSos saved, Instant receivedAt) {
        if (!saved.published()) {
            publishAlert(saved.alert(), receivedAt);
        }
        if (context.accountPlan() == Plan.PERSONAL && !saved.contactNotified()) {
            notifyEmergencyContact(saved.alert().id(), context.callerUserId(), receivedAt);
        }
    }

    private boolean publishAlert(SosAlert alert, Instant at) {
        try {
            // Two replicas may publish the same alert: acceptable because the alert id is the same.
            alertPublisher.publishSos(alert);
            sosNotices.markPublished(alert.id(), at);
            return true;
        } catch (RuntimeException ex) {
            LOG.log(System.Logger.Level.WARNING,
                    "SOS Redis publish failed alert=" + alert.id() + " cause=" + ex.getClass().getSimpleName());
            return false;
        }
    }

    private void notifyEmergencyContact(UUID alertId, @Nullable UUID createdBy, Instant at) {
        try {
            sosNotices.notifyEmergencyContact(alertId, ManageVehicleShareLinksUseCase.randomToken(), createdBy, at);
        } catch (RuntimeException ex) {
            // Never log contact email, tracking link, or exception message that may contain them.
            LOG.log(System.Logger.Level.WARNING,
                    "Emergency contact notification failed alert=" + alertId
                            + " cause=" + ex.getClass().getSimpleName());
        }
    }

    private static boolean canSendSos(VehicleSosContext context) {
        return switch (context.callerRole()) {
            case "DRIVER" -> context.callerUserId().equals(context.driverId());
            case "VEHICLE_OWNER" -> context.callerUserId().equals(context.ownerId());
            case "ACCOUNT_ADMIN" -> context.accountPlan() == Plan.PERSONAL;
            default -> false;
        };
    }

    private static void validatePosition(SendSosCommand command) {
        boolean hasLat = command.lat() != null;
        boolean hasLon = command.lon() != null;
        if (hasLat != hasLon) {
            throw new SosRejectedException(INVALID_POSITION);
        }
        if (hasLat && (command.lat() < -90 || command.lat() > 90 || command.lon() < -180 || command.lon() > 180)) {
            throw new SosRejectedException(INVALID_POSITION);
        }
    }
}
