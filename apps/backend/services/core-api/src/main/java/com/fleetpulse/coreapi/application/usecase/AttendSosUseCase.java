package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.ALERT_NOT_FOUND;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.ALREADY_ATTENDED;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.NOTE_REQUIRED;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.SOS_NOT_ALLOWED;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.time.Clock;
import java.util.UUID;

/** Closes an open SOS alert with an attend note (FTW-186). */
public class AttendSosUseCase {
    private static final System.Logger LOG = System.getLogger(AttendSosUseCase.class.getName());

    private final AccountPort accounts;
    private final SosRepositoryPort sosRepo;
    private final AlertPublisherPort alertPublisher;
    private final Clock clock;

    public AttendSosUseCase(AccountPort accounts, SosRepositoryPort sosRepo,
                            AlertPublisherPort alertPublisher, Clock clock) {
        this.accounts = accounts;
        this.sosRepo = sosRepo;
        this.alertPublisher = alertPublisher;
        this.clock = clock;
    }

    public SosAlert attend(String subject, UUID alertId, String note) {
        Account account = accounts.findBySubject(subject)
                .orElseThrow(() -> new SosRejectedException(SOS_NOT_ALLOWED));
        UUID adminUserId = sosRepo.findAdminUserId(subject, account.id())
                .orElseThrow(() -> new SosRejectedException(SOS_NOT_ALLOWED));
        if (note == null || note.isBlank()) {
            throw new SosRejectedException(NOTE_REQUIRED);
        }
        SosAlert existing = sosRepo.findAlertInAccount(account.id(), alertId)
                .orElseThrow(() -> new SosRejectedException(ALERT_NOT_FOUND));
        if (existing.closedAt() != null) {
            throw new SosRejectedException(ALREADY_ATTENDED);
        }
        SosAlert attended = sosRepo.attendAlert(account.id(), alertId, adminUserId, note.trim(), clock.instant())
                .orElseThrow(() -> new SosRejectedException(ALREADY_ATTENDED));
        try {
            alertPublisher.publishSos(attended);
        } catch (RuntimeException ex) {
            // The SOS is already closed: the other screens see it in the next GET /v1/alerts.
            LOG.log(System.Logger.Level.WARNING,
                    "SOS attended but not published alert=" + alertId + " cause=" + ex.getClass().getSimpleName());
        }
        return attended;
    }
}
