package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.INVALID_POSITION;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.POSITION_REQUIRED;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.SOS_NOT_ALLOWED;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.VEHICLE_NOT_FOUND;

import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyContactPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyEmailPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort.SavedSos;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort.VehicleSosContext;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.SendSosCommand;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Raises an SOS alert for a vehicle (FTW-186). */
public class SendSosUseCase {
    private static final System.Logger LOG = System.getLogger(SendSosUseCase.class.getName());
    private static final Duration EMERGENCY_LINK_TTL = Duration.ofHours(24);

    private final SosRepositoryPort sosRepo;
    private final LiveStatePort liveState;
    private final AlertPublisherPort alertPublisher;
    private final EmergencyContactPort emergencyContacts;
    private final ShareLinkPort shareLinks;
    private final EmergencyEmailPort emergencyEmail;
    private final Clock clock;

    public SendSosUseCase(SosRepositoryPort sosRepo, LiveStatePort liveState,
                          AlertPublisherPort alertPublisher, EmergencyContactPort emergencyContacts,
                          ShareLinkPort shareLinks, EmergencyEmailPort emergencyEmail, Clock clock) {
        this.sosRepo = sosRepo;
        this.liveState = liveState;
        this.alertPublisher = alertPublisher;
        this.emergencyContacts = emergencyContacts;
        this.shareLinks = shareLinks;
        this.emergencyEmail = emergencyEmail;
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

        if (command.clientId() != null) {
            Optional<SosAlert> existing = sosRepo.findByClientId(command.clientId());
            if (existing.isPresent()) {
                return new Result(existing.get(), false);
            }
        }

        Instant receivedAt = clock.instant();
        Instant sentAt = command.sentAt() != null ? command.sentAt() : receivedAt;
        double lat;
        double lon;
        if (command.lat() != null && command.lon() != null) {
            lat = command.lat();
            lon = command.lon();
        } else {
            var live = liveState.findLiveState(vehicleId, receivedAt)
                    .orElseThrow(() -> new SosRejectedException(POSITION_REQUIRED));
            lat = live.lat();
            lon = live.lon();
        }

        SavedSos saved = sosRepo.saveSos(context.accountId(), vehicleId, command.clientId(),
                lat, lon, sentAt, receivedAt);
        if (saved.created()) {
            alertPublisher.publishSos(saved.alert());
            if (context.accountPlan() == Plan.PERSONAL) {
                notifyEmergencyContact(context, saved.alert(), receivedAt);
            }
        }
        return new Result(saved.alert(), saved.created());
    }

    private void notifyEmergencyContact(VehicleSosContext context, SosAlert alert, Instant receivedAt) {
        emergencyContacts.findByAccountId(context.accountId()).ifPresent(contact -> {
            try {
                String token = UUID.randomUUID().toString().replace("-", "");
                VehicleShareLink link = shareLinks.save(
                        context.vehicleId(), token, receivedAt.plus(EMERGENCY_LINK_TTL));
                emergencyEmail.sendSosAlert(contact, context.plate(), "/track/" + link.token(), alert.sentAt());
            } catch (RuntimeException ex) {
                // A failed email must never lose the SOS.
                LOG.log(System.Logger.Level.WARNING,
                        "Emergency contact notification failed for alert=" + alert.id(), ex);
            }
        });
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
