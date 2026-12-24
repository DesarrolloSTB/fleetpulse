package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SignupPort;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.support.StubPaymentGateway;
import com.fleetpulse.coreapi.application.usecase.SignupRejected.Reason;
import com.fleetpulse.coreapi.domain.account.PendingAccountUser;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.SignupCommand;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FTW-184: US-01 sign-up validation, rollback, and 7-day cleanup. */
class SignupUseCaseTest {

    private final SignupPort signupPort = mock();
    private final IdentityProviderPort identity = mock();
    private final SubscriptionPort subscriptions = mock();
    private final StubPaymentGateway gateway = new StubPaymentGateway();
    private final SignupUseCase useCase = new SignupUseCase(signupPort, identity,
            new StartCheckoutUseCase(gateway, subscriptions));

    @BeforeEach
    void noOpenSessionYet() {
        when(subscriptions.findOpenCheckoutSession(any())).thenReturn(Optional.empty());
    }

    @Test
    void createsPendingAccountKeycloakAdminUserAndFirstMonthCheckout() {
        UUID accountId = UUID.randomUUID();
        when(signupPort.emailExists("admin@acme.test")).thenReturn(false);
        when(identity.createAdminUser("Ana", "admin@acme.test", "secret123")).thenReturn("kc-1");
        when(signupPort.createPendingAccount(any(), any())).thenReturn(accountId);

        SignupUseCase.Result result = useCase.signup(new SignupCommand(
                "Acme", Plan.FLEET, "Ana", "admin@acme.test", "secret123",
                8, 2, "0991234567", "Quito"));

        assertThat(result.accountId()).isEqualTo(accountId);
        assertThat(result.checkoutUrl()).startsWith("https://checkout.stripe.test/session/");
        assertThat(gateway.checkouts).singleElement().satisfies(request -> {
            assertThat(request.accountId()).isEqualTo(accountId);
            assertThat(request.plan()).isEqualTo(Plan.FLEET);
            assertThat(request.phoneVehicles()).isEqualTo(2);
            assertThat(request.gpsVehicles()).isEqualTo(8);
            assertThat(request.amount()).isEqualByComparingTo("824");
            assertThat(request.subscription()).isTrue();
        });
        verify(identity).createAdminUser("Ana", "admin@acme.test", "secret123");
        // Review 7: the session is remembered so a second checkout cannot open another one.
        verify(subscriptions).saveOpenCheckoutSession(accountId, "cs_test_1");
    }

    @Test
    void aSecondSignupCheckoutReusesTheOneOpenSession() {
        UUID accountId = UUID.randomUUID();
        when(signupPort.emailExists("admin@acme.test")).thenReturn(false);
        when(identity.createAdminUser("Ana", "admin@acme.test", "secret123")).thenReturn("kc-1");
        when(signupPort.createPendingAccount(any(), any())).thenReturn(accountId);
        when(subscriptions.findOpenCheckoutSession(accountId)).thenReturn(Optional.of("cs_old"));
        gateway.openSessions.put("cs_old", "https://checkout.stripe.test/reused");

        SignupUseCase.Result result = useCase.signup(new SignupCommand(
                "Acme", Plan.FLEET, "Ana", "admin@acme.test", "secret123",
                8, 2, "0991234567", "Quito"));

        assertThat(result.checkoutUrl()).isEqualTo("https://checkout.stripe.test/reused");
        assertThat(gateway.checkouts).isEmpty();
    }

    @Test
    void keepsThePendingAccountWithoutCheckoutUrlWhenStripeFails() {
        PaymentGateway failing = mock();
        when(failing.createCheckout(any())).thenThrow(new PaymentGatewayException("Stripe down"));
        SignupUseCase failingUseCase = new SignupUseCase(signupPort, identity,
                new StartCheckoutUseCase(failing, subscriptions));
        UUID accountId = UUID.randomUUID();
        when(identity.createAdminUser("Ana", "a@acme.test", "secret123")).thenReturn("kc-2");
        when(signupPort.createPendingAccount(any(), any())).thenReturn(accountId);

        SignupUseCase.Result result = failingUseCase.signup(new SignupCommand(
                "Acme", Plan.PERSONAL, "Ana", "a@acme.test", "secret123", 0, 1, null, null));

        assertThat(result.accountId()).isEqualTo(accountId);
        assertThat(result.checkoutUrl()).isNull();
        verify(signupPort, never()).deleteAccount(any());
        verify(identity, never()).deleteUser(any());
    }

    @Test
    void deletesTheAccountAndKeycloakUserOnAnUnexpectedError() {
        PaymentGateway failing = mock();
        when(failing.createCheckout(any())).thenThrow(new IllegalStateException("Unexpected"));
        SignupUseCase failingUseCase = new SignupUseCase(signupPort, identity,
                new StartCheckoutUseCase(failing, subscriptions));
        UUID accountId = UUID.randomUUID();
        when(signupPort.emailExists("a@acme.test")).thenReturn(false);
        when(identity.createAdminUser("Ana", "a@acme.test", "secret123")).thenReturn("kc-2");
        when(signupPort.createPendingAccount(any(), any())).thenReturn(accountId);

        assertThatThrownBy(() -> failingUseCase.signup(new SignupCommand(
                "Acme", Plan.PERSONAL, "Ana", "a@acme.test", "secret123", 0, 1, null, null)))
                .hasMessage("Unexpected");
        verify(signupPort).deleteAccount(accountId);
        verify(identity).deleteUser("kc-2");
    }

    @Test
    void rejectsDuplicateEmailWithEmailTaken() {
        when(signupPort.emailExists("used@acme.test")).thenReturn(true);

        assertRejected(new SignupCommand(
                "Acme", Plan.PERSONAL, "Ana", "used@acme.test", "secret123", 0, 1, null, null),
                Reason.EMAIL_TAKEN);
        verify(identity, never()).createAdminUser(any(), any(), any());
    }

    @Test
    void rejectsGpsVehiclesWithoutContactPhoneOrCity() {
        assertRejected(new SignupCommand(
                "Acme", Plan.FLEET, "Ana", "a@acme.test", "secret123", 1, 0, null, "Quito"),
                Reason.CONTACT_REQUIRED);
        assertRejected(new SignupCommand(
                "Acme", Plan.FLEET, "Ana", "a@acme.test", "secret123", 1, 0, "0991234567", " "),
                Reason.CONTACT_REQUIRED);
    }

    @Test
    void rejectsZeroOrOverPlanLimitVehicles() {
        assertRejected(new SignupCommand(
                "Acme", Plan.PERSONAL, "Ana", "a@acme.test", "secret123", 0, 0, null, null),
                Reason.INVALID_VEHICLE_COUNT);
        assertRejected(new SignupCommand(
                "Acme", Plan.PERSONAL, "Ana", "a@acme.test", "secret123", 2, 2, "099", "Quito"),
                Reason.INVALID_VEHICLE_COUNT);
        assertRejected(new SignupCommand(
                "Acme", Plan.FLEET, "Ana", "a@acme.test", "secret123", 20, 6, "099", "Quito"),
                Reason.INVALID_VEHICLE_COUNT);
        assertRejected(new SignupCommand(
                "Acme", Plan.BUSINESS, "Ana", "a@acme.test", "secret123", 50, 51, "099", "Quito"),
                Reason.INVALID_VEHICLE_COUNT);
    }

    @Test
    void leavesNoAccountInDbWhenKeycloakFails() {
        when(signupPort.emailExists("a@acme.test")).thenReturn(false);
        when(identity.createAdminUser("Ana", "a@acme.test", "secret123"))
                .thenThrow(new IllegalStateException("Keycloak down"));

        assertThatThrownBy(() -> useCase.signup(new SignupCommand(
                "Acme", Plan.PERSONAL, "Ana", "a@acme.test", "secret123", 0, 1, null, null)))
                .isInstanceOf(IllegalStateException.class);
        verify(signupPort, never()).createPendingAccount(any(), any());
    }

    @Test
    void deletesKeycloakUserWhenDbSaveFails() {
        when(signupPort.emailExists("a@acme.test")).thenReturn(false);
        when(identity.createAdminUser("Ana", "a@acme.test", "secret123")).thenReturn("kc-99");
        when(signupPort.createPendingAccount(any(), any())).thenThrow(new RuntimeException("DB error"));

        assertThatThrownBy(() -> useCase.signup(new SignupCommand(
                "Acme", Plan.PERSONAL, "Ana", "a@acme.test", "secret123", 0, 1, null, null)))
                .isInstanceOf(RuntimeException.class);
        verify(identity).deleteUser("kc-99");
    }

    @Test
    void purgeDeletesExpiredPendingAccountsAndTheirKeycloakUsers() {
        Instant now = Instant.parse("2026-12-17T12:00:00Z");
        StartCheckoutUseCase startCheckout = mock();
        PurgePendingAccountsUseCase purge = new PurgePendingAccountsUseCase(
                signupPort, identity, startCheckout, Clock.fixed(now, ZoneOffset.UTC));
        UUID id1 = UUID.randomUUID();
        when(signupPort.findPendingOlderThan(Instant.parse("2026-12-10T12:00:00Z")))
                .thenReturn(List.of(new PendingAccountUser(id1, "kc-old")));
        when(signupPort.purgePendingAccount(eq(id1), any())).thenAnswer(inv -> {
            inv.<Runnable>getArgument(1).run();
            return true;
        });

        int count = purge.purgeOlderThan(Duration.ofDays(7));

        assertThat(count).isEqualTo(1);
        verify(startCheckout).expireOpen(id1);
        verify(identity).deleteUser("kc-old");
    }

    private void assertRejected(SignupCommand cmd, Reason reason) {
        assertThatThrownBy(() -> useCase.signup(cmd))
                .isInstanceOfSatisfying(SignupRejected.class, r -> assertThat(r.reason()).isEqualTo(reason));
    }
}
