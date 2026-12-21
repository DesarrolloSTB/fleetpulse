package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.SignupRejected.Reason.CONTACT_REQUIRED;
import static com.fleetpulse.coreapi.application.usecase.SignupRejected.Reason.EMAIL_TAKEN;
import static com.fleetpulse.coreapi.application.usecase.SignupRejected.Reason.INVALID_VEHICLE_COUNT;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.SignupPort;
import com.fleetpulse.coreapi.domain.account.SignupCommand;
import java.util.Map;
import java.util.UUID;

/**
 * Registers a new {@code PENDING_PAYMENT} account and its {@code ACCOUNT_ADMIN} user in Keycloak
 * (FTW-184, US-01). If Keycloak fails, no account is left in the database; if DB fails, the
 * Keycloak user is deleted.
 */
public class SignupUseCase {
    private final SignupPort signupPort;
    private final IdentityProviderPort identity;
    private final StartCheckoutUseCase startCheckout;

    public SignupUseCase(SignupPort signupPort, IdentityProviderPort identity,
                         StartCheckoutUseCase startCheckout) {
        this.signupPort = signupPort;
        this.identity = identity;
        this.startCheckout = startCheckout;
    }

    /** The new account and the Checkout URL of its first month. */
    public record Result(UUID accountId, String checkoutUrl) {
    }

    public Result signup(SignupCommand command) {
        if (command.gpsVehicles() < 0 || command.phoneVehicles() < 0) {
            throw new SignupRejected(INVALID_VEHICLE_COUNT);
        }
        int totalVehicles = command.gpsVehicles() + command.phoneVehicles();
        if (!command.plan().allowsVehicleCount(totalVehicles)) {
            throw new SignupRejected(INVALID_VEHICLE_COUNT,
                    Map.of("maxVehicles", command.plan().maxVehicles().getAsInt()));
        }
        if (command.gpsVehicles() > 0 && (isBlank(command.contactPhone()) || isBlank(command.city()))) {
            throw new SignupRejected(CONTACT_REQUIRED);
        }
        String normalizedEmail = command.email().trim().toLowerCase();
        if (signupPort.emailExists(normalizedEmail)) {
            throw new SignupRejected(EMAIL_TAKEN);
        }

        String keycloakId;
        try {
            keycloakId = identity.createAdminUser(command.adminName().trim(), normalizedEmail, command.password());
        } catch (UserManagementRejected rejected) {
            if (rejected.reason() == UserManagementRejected.Reason.EMAIL_TAKEN) {
                throw new SignupRejected(EMAIL_TAKEN);
            }
            throw rejected;
        }

        UUID accountId = null;
        try {
            SignupCommand normalized = new SignupCommand(
                    command.accountName().trim(),
                    command.plan(),
                    command.adminName().trim(),
                    normalizedEmail,
                    command.password(),
                    command.gpsVehicles(),
                    command.phoneVehicles(),
                    trimToNull(command.contactPhone()),
                    trimToNull(command.city()));
            accountId = signupPort.createPendingAccount(normalized, keycloakId);
            String checkoutUrl = startCheckout.forSignup(accountId, normalizedEmail, command.plan(),
                    command.phoneVehicles(), command.gpsVehicles());
            return new Result(accountId, checkoutUrl);
        } catch (RuntimeException failure) {
            if (accountId != null) {
                try {
                    signupPort.deleteAccount(accountId);
                } catch (RuntimeException cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            try {
                identity.deleteUser(keycloakId);
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
