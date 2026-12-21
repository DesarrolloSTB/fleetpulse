package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.CONTACT_NOT_ALLOWED;
import static com.fleetpulse.coreapi.application.usecase.SosRejectedException.Reason.CONTACT_NOT_FOUND;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyContactPort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.EmergencyContact;
import java.util.UUID;

/** Manages the emergency contact of a Personal account (FTW-186). */
public class ManageEmergencyContactUseCase {
    private final AccountPort accounts;
    private final SosRepositoryPort sosRepo;
    private final EmergencyContactPort contacts;

    public ManageEmergencyContactUseCase(AccountPort accounts, SosRepositoryPort sosRepo,
                                         EmergencyContactPort contacts) {
        this.accounts = accounts;
        this.sosRepo = sosRepo;
        this.contacts = contacts;
    }

    public EmergencyContact get(String subject) {
        UUID accountId = personalAdminAccountId(subject);
        return contacts.findByAccountId(accountId)
                .orElseThrow(() -> new SosRejectedException(CONTACT_NOT_FOUND));
    }

    public EmergencyContact set(String subject, EmergencyContact contact) {
        UUID accountId = personalAdminAccountId(subject);
        EmergencyContact normalized = new EmergencyContact(
                contact.name().trim(), contact.phone().trim(), contact.email().trim());
        return contacts.save(accountId, normalized);
    }

    private UUID personalAdminAccountId(String subject) {
        Account account = accounts.findBySubject(subject)
                .orElseThrow(() -> new SosRejectedException(CONTACT_NOT_ALLOWED));
        if (account.plan() != Plan.PERSONAL || sosRepo.findAdminUserId(subject, account.id()).isEmpty()) {
            throw new SosRejectedException(CONTACT_NOT_ALLOWED);
        }
        return account.id();
    }
}
