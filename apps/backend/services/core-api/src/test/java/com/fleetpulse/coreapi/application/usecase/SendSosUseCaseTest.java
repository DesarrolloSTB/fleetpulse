package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyContactPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyEmailPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.SosNoticePort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.EmergencyContact;
import com.fleetpulse.coreapi.domain.sos.SavedSos;
import com.fleetpulse.coreapi.domain.sos.SendSosCommand;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import com.fleetpulse.coreapi.domain.sos.VehicleSosContext;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SendSosUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-21T18:00:00Z");
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final UUID DRIVER = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    private final SosRepositoryPort sosRepo = mock();
    private final SosNoticePort sosNotices = mock();
    private final LiveStatePort liveState = mock();
    private final AlertPublisherPort alertPublisher = mock();
    private final EmergencyContactPort emergencyContacts = mock();
    private final ShareLinkPort shareLinks = mock();
    private final EmergencyEmailPort emergencyEmail = mock();
    private final SendSosUseCase useCase = new SendSosUseCase(
            sosRepo, sosNotices, liveState, alertPublisher, emergencyContacts, shareLinks, emergencyEmail,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void rejectsDriverOnAnotherVehicleAndFleetAdmin() {
        when(sosRepo.findVehicleContext("other-driver", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(UUID.randomUUID(), ACCOUNT, "DRIVER", Plan.FLEET, VEHICLE, DRIVER, OWNER, "A-001")));
        assertThatThrownBy(() -> useCase.send("other-driver", VEHICLE, new SendSosCommand(null, -0.2, -78.5, null)))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.SOS_NOT_ALLOWED));

        when(sosRepo.findVehicleContext("fleet-admin", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(ADMIN, ACCOUNT, "ACCOUNT_ADMIN", Plan.FLEET, VEHICLE, DRIVER, OWNER, "A-001")));
        assertThatThrownBy(() -> useCase.send("fleet-admin", VEHICLE, new SendSosCommand(null, -0.2, -78.5, null)))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.SOS_NOT_ALLOWED));
    }

    @Test
    void allowsOwnerOnOwnVehicleAndPersonalAdminAndUsesLastKnownPositionFallback() {
        when(sosRepo.findVehicleContext("owner", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(OWNER, ACCOUNT, "VEHICLE_OWNER", Plan.FLEET, VEHICLE, DRIVER, OWNER, "A-001")));
        when(liveState.findLiveState(VEHICLE, NOW)).thenReturn(Optional.of(
                new LiveState(-0.18, -78.48, 40.0, 90.0, true, NOW, true, VehicleStatus.ONLINE, null, null,
                        null, null, null, null, null)));
        SosAlert expected = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, OWNER,
                NOW, NOW, NOW, null, -0.18, -78.48, NOW, null, null);
        when(sosRepo.saveSos(ACCOUNT, VEHICLE, null, -0.18, -78.48, NOW, NOW, NOW))
                .thenReturn(new SavedSos(expected, true));

        var result = useCase.send("owner", VEHICLE, new SendSosCommand(null, null, null, null));
        assertThat(result.created()).isTrue();
        assertThat(result.alert()).isEqualTo(expected);
        verify(alertPublisher).publishSos(expected);

        when(sosRepo.findVehicleContext("personal-admin", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(ADMIN, ACCOUNT, "ACCOUNT_ADMIN", Plan.PERSONAL, VEHICLE, null, null, "P-001")));
        Instant clientTime = Instant.parse("2026-12-21T17:30:00Z");
        UUID clientId = UUID.randomUUID();
        SosAlert personalAlert = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, null,
                clientTime, clientTime, NOW, null, -0.22, -78.51, NOW, null, null);
        when(sosRepo.saveSos(ACCOUNT, VEHICLE, clientId, -0.22, -78.51, clientTime, clientTime, NOW))
                .thenReturn(new SavedSos(personalAlert, true));

        var personalResult = useCase.send("personal-admin", VEHICLE,
                new SendSosCommand(clientId, -0.22, -78.51, clientTime));
        assertThat(personalResult.alert().sentAt()).isEqualTo(clientTime);
        assertThat(personalResult.alert().receivedAt()).isEqualTo(NOW);
    }

    @Test
    void sosIsSavedWithTheAgeOfTheLastPositionAndWithoutOneWhenUnknownOrRedisIsDown() {
        when(sosRepo.findVehicleContext("driver", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(DRIVER, ACCOUNT, "DRIVER", Plan.FLEET, VEHICLE, DRIVER, OWNER, "A-001")));
        SosAlert alert = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, OWNER,
                NOW, NOW, NOW, null, null, null, null, null, null);
        when(sosRepo.saveSos(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new SavedSos(alert, true));
        Instant threeDaysAgo = NOW.minus(Duration.ofDays(3));
        when(liveState.findLiveState(VEHICLE, NOW))
                .thenReturn(Optional.of(new LiveState(
                        -0.18, -78.48, null, null, null, threeDaysAgo, false, VehicleStatus.NO_SIGNAL, null, null,
                        null, null, null, null, null)))
                .thenReturn(Optional.empty())
                .thenThrow(new IllegalStateException("Redis down"));
        SendSosCommand noPosition = new SendSosCommand(null, null, null, null);

        useCase.send("driver", VEHICLE, noPosition);
        verify(sosRepo).saveSos(ACCOUNT, VEHICLE, null, -0.18, -78.48, threeDaysAgo, NOW, NOW);

        useCase.send("driver", VEHICLE, noPosition);
        useCase.send("driver", VEHICLE, noPosition);
        verify(sosRepo, org.mockito.Mockito.times(2)).saveSos(ACCOUNT, VEHICLE, null, null, null, null, NOW, NOW);
        verify(alertPublisher, org.mockito.Mockito.times(3)).publishSos(alert);
    }

    @Test
    void returnsExistingAlertOnDuplicateClientIdAndValidatesPartialPosition() {
        when(sosRepo.findVehicleContext("driver", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(DRIVER, ACCOUNT, "DRIVER", Plan.FLEET, VEHICLE, DRIVER, OWNER, "A-001")));
        assertThatThrownBy(() -> useCase.send("driver", VEHICLE, new SendSosCommand(null, -0.2, null, null)))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.INVALID_POSITION));

        UUID clientId = UUID.randomUUID();
        SosAlert existing = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, OWNER,
                NOW, NOW, NOW, null, -0.2, -78.5, NOW, null, null);
        when(sosRepo.findByClientId(VEHICLE, clientId)).thenReturn(Optional.of(new SavedSos(existing, false, true, true)));

        var retry = useCase.send("driver", VEHICLE, new SendSosCommand(clientId, -0.2, -78.5, NOW));
        assertThat(retry.created()).isFalse();
        assertThat(retry.alert()).isEqualTo(existing);
        verify(sosRepo, never()).saveSos(any(), any(), eq(clientId), any(), any(), any(), any(), any());
        verify(alertPublisher, never()).publishSos(any());
    }

    @Test
    void personalSosCreates24hShareLinkAndSurvivesFailedEmail() {
        when(sosRepo.findVehicleContext("personal-admin", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(ADMIN, ACCOUNT, "ACCOUNT_ADMIN", Plan.PERSONAL, VEHICLE, null, null, "P-001")));
        SosAlert personalAlert = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, null,
                NOW, NOW, NOW, null, -0.22, -78.51, NOW, null, null);
        when(sosRepo.saveSos(ACCOUNT, VEHICLE, null, -0.22, -78.51, NOW, NOW, NOW))
                .thenReturn(new SavedSos(personalAlert, true));
        when(emergencyEmail.isConfigured()).thenReturn(true);
        EmergencyContact contact = new EmergencyContact("Ana", "+593991112222", "ana@example.org");
        when(emergencyContacts.findByAccountId(ACCOUNT)).thenReturn(Optional.of(contact));
        when(shareLinks.save(eq(VEHICLE), anyString(), eq(NOW.plus(Duration.ofHours(24))), eq(ADMIN), isNull()))
                .thenReturn(new VehicleShareLink(UUID.randomUUID(), "tok24h", "VEHICLE", VEHICLE,
                        NOW.plus(Duration.ofHours(24)), false, null, null, null));
        doThrow(new IllegalStateException("SMTP down"))
                .when(emergencyEmail).sendSosAlert(contact, "P-001", "/track/tok24h", NOW);

        var result = useCase.send("personal-admin", VEHICLE, new SendSosCommand(null, -0.22, -78.51, NOW));
        assertThat(result.created()).isTrue();
        assertThat(result.alert()).isEqualTo(personalAlert);
        verify(emergencyEmail).sendSosAlert(contact, "P-001", "/track/tok24h", NOW);
    }

    @Test
    void redisFailureStillNotifiesContactAndRetryPublishesOnceWithoutReNotifyingContact() {
        UUID clientId = UUID.randomUUID();
        when(sosRepo.findVehicleContext("personal-admin", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(ADMIN, ACCOUNT, "ACCOUNT_ADMIN", Plan.PERSONAL, VEHICLE, null, null, "P-001")));
        SosAlert alert = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, null,
                NOW, NOW, NOW, null, -0.22, -78.51, NOW, null, null);
        when(sosRepo.findByClientId(VEHICLE, clientId))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new SavedSos(alert, false, false, true)));
        when(sosRepo.saveSos(ACCOUNT, VEHICLE, clientId, -0.22, -78.51, NOW, NOW, NOW))
                .thenReturn(new SavedSos(alert, true, false, false));
        when(emergencyEmail.isConfigured()).thenReturn(true);
        EmergencyContact contact = new EmergencyContact("Ana", "+593991112222", "ana@example.org");
        when(emergencyContacts.findByAccountId(ACCOUNT)).thenReturn(Optional.of(contact));
        when(shareLinks.save(eq(VEHICLE), anyString(), eq(NOW.plus(Duration.ofHours(24))), eq(ADMIN), isNull()))
                .thenReturn(new VehicleShareLink(UUID.randomUUID(), "tok24h", "VEHICLE", VEHICLE,
                        NOW.plus(Duration.ofHours(24)), false, null, null, null));
        doThrow(new IllegalStateException("Redis down"))
                .doNothing()
                .when(alertPublisher).publishSos(alert);

        var first = useCase.send("personal-admin", VEHICLE, new SendSosCommand(clientId, -0.22, -78.51, NOW));
        assertThat(first.created()).isTrue();
        verify(emergencyEmail).sendSosAlert(contact, "P-001", "/track/tok24h", NOW);

        // Retry after Redis recovers: publishes once, does not re-notify contact
        var retry = useCase.send("personal-admin", VEHICLE, new SendSosCommand(clientId, -0.22, -78.51, NOW));
        assertThat(retry.created()).isFalse();
        verify(alertPublisher, org.mockito.Mockito.times(2)).publishSos(alert);
        verify(emergencyEmail, org.mockito.Mockito.times(1)).sendSosAlert(any(), anyString(), anyString(), any());
    }

    @Test
    void clampsFutureSentAtToReceivedAtAndUsesShareLinkTokenFormat() {
        when(sosRepo.findVehicleContext("personal-admin", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(ADMIN, ACCOUNT, "ACCOUNT_ADMIN", Plan.PERSONAL, VEHICLE, null, null, "P-001")));
        Instant future = NOW.plus(Duration.ofHours(2));
        SosAlert alert = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, null,
                NOW, NOW, NOW, null, -0.22, -78.51, NOW, null, null);
        when(sosRepo.saveSos(ACCOUNT, VEHICLE, null, -0.22, -78.51, NOW, NOW, NOW))
                .thenReturn(new SavedSos(alert, true));
        when(emergencyEmail.isConfigured()).thenReturn(true);
        EmergencyContact contact = new EmergencyContact("Ana", "+593991112222", "ana@example.org");
        when(emergencyContacts.findByAccountId(ACCOUNT)).thenReturn(Optional.of(contact));
        ArgumentCaptor<String> tokenCaptor = ArgumentCaptor.forClass(String.class);
        when(shareLinks.save(eq(VEHICLE), tokenCaptor.capture(), eq(NOW.plus(Duration.ofHours(24))), eq(ADMIN), isNull()))
                .thenReturn(new VehicleShareLink(UUID.randomUUID(), "tok", "VEHICLE", VEHICLE,
                        NOW.plus(Duration.ofHours(24)), false, null, null, null));

        useCase.send("personal-admin", VEHICLE, new SendSosCommand(null, -0.22, -78.51, future));
        verify(sosRepo).saveSos(ACCOUNT, VEHICLE, null, -0.22, -78.51, NOW, NOW, NOW);
        // 24-byte Base64 URL-safe without padding = 32 chars with [A-Za-z0-9_-]
        assertThat(tokenCaptor.getValue()).matches("[A-Za-z0-9_-]{32}");
    }

    @Test
    void doesNotCreateShareLinkWhenMailIsNotConfigured() {
        when(sosRepo.findVehicleContext("personal-admin", VEHICLE)).thenReturn(Optional.of(
                new VehicleSosContext(ADMIN, ACCOUNT, "ACCOUNT_ADMIN", Plan.PERSONAL, VEHICLE, null, null, "P-001")));
        SosAlert alert = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, null,
                NOW, NOW, NOW, null, -0.22, -78.51, NOW, null, null);
        when(sosRepo.saveSos(ACCOUNT, VEHICLE, null, -0.22, -78.51, NOW, NOW, NOW))
                .thenReturn(new SavedSos(alert, true, false, false));
        when(emergencyEmail.isConfigured()).thenReturn(false);

        useCase.send("personal-admin", VEHICLE, new SendSosCommand(null, -0.22, -78.51, NOW));
        verify(shareLinks, never()).save(any(), anyString(), any(), any(), any());
        verify(sosNotices, never()).markContactNotified(any(), any());
    }

    @Test
    void publishPendingAlertsContinuesPastOneFailingSos() {
        SosAlert failing = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, OWNER,
                NOW, NOW, NOW, null, -0.2, -78.5, NOW, null, null);
        SosAlert succeeding = new SosAlert(UUID.randomUUID(), ACCOUNT, VEHICLE, OWNER,
                NOW, NOW, NOW, null, -0.21, -78.51, NOW, null, null);
        when(sosNotices.findUndeliveredOpenSos(50)).thenReturn(java.util.List.of(failing, succeeding));
        doThrow(new IllegalStateException("Redis down")).when(alertPublisher).publishSos(failing);

        int delivered = useCase.publishPendingAlerts(50);

        assertThat(delivered).isEqualTo(1);
        verify(sosNotices, never()).markPublished(eq(failing.id()), any());
        verify(sosNotices).markPublished(succeeding.id(), NOW);
    }
}
