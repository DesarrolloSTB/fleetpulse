package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.MainAdminPort;
import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.application.port.out.UserDirectoryPort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.support.StubPaymentGateway;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FTW-77: GET/PUT subscription rules: checkout, difference, downgrade limit and cancel. */
class ManageSubscriptionUseCaseTest {

    private final SubscriptionPort subscriptions = mock();
    private final MainAdminPort mainAdmins = mock();
    private final VehicleRegistryPort registry = mock();
    private final UserDirectoryPort users = mock();
    private final StubPaymentGateway gateway = new StubPaymentGateway();
    private final ManageSubscriptionUseCase useCase = new ManageSubscriptionUseCase(
            subscriptions, new StartCheckoutUseCase(gateway, subscriptions), gateway, registry,
            users, new RequireMainAdminUseCase(mainAdmins));
    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void mainAdminPasses() {
        when(mainAdmins.isMainAdmin(any())).thenReturn(true);
        when(subscriptions.findOpenCheckoutSession(any())).thenReturn(Optional.empty());
    }

    @Test
    void getReturnsSubscriptionOrRejectsAUserWithoutAccount() {
        Subscription subscription = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(subscription));

        assertThat(useCase.get("admin-a")).isEqualTo(subscription);
        assertThatThrownBy(() -> useCase.get("nobody"))
                .isInstanceOfSatisfying(SubscriptionRejected.class,
                        r -> assertThat(r.reason()).isEqualTo(SubscriptionRejected.Reason.NO_ACCOUNT));
    }

    @Test
    void aSecondAdminIsRejectedWhileTheMainAdminPasses() {
        when(mainAdmins.isMainAdmin("admin-b")).thenReturn(false);
        Subscription subscription = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(subscription));

        assertThatThrownBy(() -> useCase.get("admin-b"))
                .isInstanceOf(MainAdminRequiredException.class);
        assertThatThrownBy(() -> useCase.update("admin-b", change(null, null, null, true)))
                .isInstanceOf(MainAdminRequiredException.class);
        assertThat(useCase.get("admin-a")).isEqualTo(subscription);
    }

    @Test
    void pendingPaymentUpdateReusesTheOneOpenCheckoutSession() {
        // Review 7: a second checkout request reuses the open session instead of opening another
        // one that could also be paid.
        Subscription pending = subscription(Plan.FLEET, AccountStatus.PENDING_PAYMENT, 2, 8);
        when(subscriptions.findBySubject("pending")).thenReturn(Optional.of(pending));
        when(subscriptions.findOpenCheckoutSession(accountId)).thenReturn(Optional.of("cs_old"));
        gateway.openSessions.put("cs_old", "https://checkout.stripe.test/reused");

        var result = useCase.update("pending", change(null, null, null, false));

        assertThat(result.checkoutUrl()).isEqualTo("https://checkout.stripe.test/reused");
        assertThat(gateway.checkouts).isEmpty();
        verify(subscriptions, never()).save(any());
    }

    @Test
    void pendingPaymentUpdateCreatesANewFirstMonthCheckoutWithoutSaving() {
        Subscription pending = subscription(Plan.FLEET, AccountStatus.PENDING_PAYMENT, 2, 8);
        when(subscriptions.findBySubject("pending")).thenReturn(Optional.of(pending));
        when(subscriptions.findAdminEmail("pending")).thenReturn(Optional.of("ana@acme.test"));

        var result = useCase.update("pending", change(null, null, null, false));

        assertThat(result.checkoutUrl()).startsWith("https://checkout.stripe.test/");
        assertThat(result.subscription()).isEqualTo(pending);
        assertThat(gateway.checkouts).singleElement().satisfies(request -> {
            assertThat(request.accountId()).isEqualTo(accountId);
            assertThat(request.customerEmail()).isEqualTo("ana@acme.test");
            assertThat(request.phoneVehicles()).isEqualTo(2);
            assertThat(request.gpsVehicles()).isEqualTo(8);
            assertThat(request.amount()).isEqualByComparingTo("824");
            assertThat(request.subscription()).isTrue();
        });
        verify(subscriptions, never()).save(any());
    }

    @Test
    void upgradePlanChargesTheDifferenceAndDoesNotSaveUntilPaid() {
        Subscription fleet = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(fleet));

        var result = useCase.update("admin-a", change(Plan.BUSINESS, null, null, false));

        assertThat(result.checkoutUrl()).isNotBlank();
        assertThat(result.subscription().plan()).isEqualTo(Plan.FLEET);
        assertThat(gateway.checkouts).singleElement().satisfies(request -> {
            assertThat(request.customerId()).isEqualTo("cus_1");
            assertThat(request.plan()).isEqualTo(Plan.BUSINESS);
            assertThat(request.amount()).isEqualByComparingTo("30");
            assertThat(request.subscription()).isFalse();
        });
        verify(subscriptions, never()).save(any());
    }

    @Test
    void moreGpsVehiclesChargesTheDevicePlusTheMonthlyDifference() {
        Subscription fleet = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(fleet));

        useCase.update("admin-a", change(null, null, 10, false));

        assertThat(gateway.checkouts).singleElement().satisfies(request -> {
            assertThat(request.plan()).isEqualTo(Plan.FLEET);
            assertThat(request.phoneVehicles()).isEqualTo(2);
            assertThat(request.gpsVehicles()).isEqualTo(10);
            assertThat(request.amount()).isEqualByComparingTo("202");
            assertThat(request.subscription()).isFalse();
        });
    }

    @Test
    void downgradeAppliesWhenVehiclesFitAndRejectsWithWhatToRemoveWhenTheyDoNot() {
        Subscription smallFleet = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 1);
        when(subscriptions.findBySubject("small")).thenReturn(Optional.of(smallFleet));
        AtomicReference<Subscription> saved = lockedRowIs(smallFleet);

        var applied = useCase.update("small", change(Plan.PERSONAL, null, null, false));
        assertThat(applied.subscription().plan()).isEqualTo(Plan.PERSONAL);
        assertThat(applied.checkoutUrl()).isNull();
        assertThat(gateway.checkouts).isEmpty();
        assertThat(saved.get()).isEqualTo(applied.subscription());

        Subscription bigFleet = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("big")).thenReturn(Optional.of(bigFleet));
        assertThatThrownBy(() -> useCase.update("big", change(Plan.PERSONAL, null, null, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, rejected -> {
                    assertThat(rejected.reason()).isEqualTo(SubscriptionRejected.Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejected.details()).containsEntry("maxVehicles", 3)
                            .containsEntry("vehicles", 10)
                            .containsEntry("removeFirst", 7);
                });
        assertThatThrownBy(() -> useCase.update("big", change(null, 0, 0, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class,
                        r -> assertThat(r.reason()).isEqualTo(SubscriptionRejected.Reason.INVALID_VEHICLE_COUNT));
    }

    @Test
    void cancelRequestsCancellationAtPeriodEndAndCanceledAccountCannotChange() {
        Subscription active = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(active));

        var result = useCase.update("admin-a", change(null, null, null, true));

        assertThat(result.subscription()).isEqualTo(active);
        assertThat(result.checkoutUrl()).isNull();
        assertThat(gateway.canceledSubscriptions).containsExactly("sub_1");
        assertThat(gateway.checkouts).isEmpty();
        verify(subscriptions, never()).save(any());

        Subscription canceled = new Subscription(accountId, Plan.FLEET, AccountStatus.CANCELED, null,
                2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findBySubject("gone")).thenReturn(Optional.of(canceled));
        assertThatThrownBy(() -> useCase.update("gone", change(null, null, null, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class,
                        r -> assertThat(r.reason()).isEqualTo(SubscriptionRejected.Reason.CANCELED));
    }

    @Test
    void samePlanAndCountsCallsUpdateSubscriptionItemsOnceToClearPendingCancel() {
        Subscription active = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(active));
        lockedRowIs(active);

        useCase.update("admin-a", change(Plan.FLEET, 2, 8, false));

        assertThat(gateway.subscriptionUpdates)
                .containsExactly(new StubPaymentGateway.ItemsUpdate("sub_1", Plan.FLEET, 2, 8));
    }

    @Test
    void anOverdueAccountPaysTheFailedInvoiceInThePortalInsteadOfADifference() {
        for (AccountStatus overdue : List.of(AccountStatus.GRACE, AccountStatus.READ_ONLY)) {
            when(subscriptions.findBySubject("ro"))
                    .thenReturn(Optional.of(subscription(Plan.FLEET, overdue, 2, 8)));

            var result = useCase.update("ro", change(Plan.BUSINESS, null, null, false));

            assertThat(result.checkoutUrl()).isEqualTo("https://billing.stripe.test/portal");
            assertThat(result.subscription().status()).isEqualTo(overdue);
        }
        assertThat(gateway.checkouts).isEmpty();
        verify(subscriptions, never()).applyLockedChange(any(), any());
    }

    @Test
    void aStripeFailureOnADowngradeSavesNothing() {
        PaymentGateway failing = mock();
        doThrow(new PaymentGatewayException("Stripe down"))
                .when(failing).updateSubscriptionItems("sub_1", Plan.PERSONAL, 2, 1);
        ManageSubscriptionUseCase failingCase = new ManageSubscriptionUseCase(subscriptions,
                new StartCheckoutUseCase(failing, subscriptions), failing, registry,
                users, new RequireMainAdminUseCase(mainAdmins));
        Subscription smallFleet = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 1);
        when(subscriptions.findBySubject("small")).thenReturn(Optional.of(smallFleet));
        AtomicReference<Subscription> saved = lockedRowIs(smallFleet);

        assertThatThrownBy(() -> failingCase.update("small", change(Plan.PERSONAL, null, null, false)))
                .isInstanceOf(PaymentGatewayException.class);
        assertThat(saved.get()).isNull();
    }

    @Test
    void aDowngradeDoesNotOverwriteAPaymentThatArrivedMeanwhile() {
        Subscription read = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 1);
        when(subscriptions.findBySubject("small")).thenReturn(Optional.of(read));
        AtomicReference<Subscription> saved = lockedRowIs(subscription(Plan.BUSINESS, AccountStatus.ACTIVE, 2, 1));

        assertThatThrownBy(() -> useCase.update("small", change(Plan.PERSONAL, null, null, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, r -> assertThat(r.reason())
                        .isEqualTo(SubscriptionRejected.Reason.PAYMENT_IN_PROGRESS));
        assertThat(saved.get()).isNull();
        assertThat(gateway.subscriptionUpdates).isEmpty();
    }

    @Test
    void aNewChangeExpiresThePreviousOpenCheckout() {
        when(subscriptions.findBySubject("admin-a"))
                .thenReturn(Optional.of(subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8)));
        when(subscriptions.findOpenCheckoutSession(accountId)).thenReturn(Optional.of("cs_old"));
        gateway.openSessions.put("cs_old", "https://checkout.stripe.test/old");

        var result = useCase.update("admin-a", change(null, 3, null, false));

        assertThat(gateway.expiredSessions).containsExactly("cs_old");
        assertThat(result.checkoutUrl()).isNotEqualTo("https://checkout.stripe.test/old");
        verify(subscriptions).saveOpenCheckoutSession(accountId, "cs_test_1");
    }

    @Test
    void aFreeDowngradeExpiresTheOpenCheckoutOfThePreviousPlan() {
        Subscription fleet = subscription(Plan.FLEET, AccountStatus.ACTIVE, 10, 0);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(fleet));
        when(subscriptions.findOpenCheckoutSession(accountId)).thenReturn(Optional.of("cs_11_vehicles"));
        gateway.openSessions.put("cs_11_vehicles", "https://checkout.stripe.test/old");
        AtomicReference<Subscription> saved = lockedRowIs(fleet);

        useCase.update("admin-a", change(null, 1, null, false));

        assertThat(gateway.expiredSessions).containsExactly("cs_11_vehicles");
        assertThat(saved.get().phoneVehicles()).isEqualTo(1);
    }

    @Test
    void personalIsRejectedWhileTheAccountHasOtherUsers() {
        when(subscriptions.findBySubject("small"))
                .thenReturn(Optional.of(subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 1)));
        when(users.list(accountId)).thenReturn(List.of(
                new ManagedUser(UUID.randomUUID(), "Main", "m@x.test", ManagedRole.ACCOUNT_ADMIN, false, List.of()),
                new ManagedUser(UUID.randomUUID(), "Driver", "d@x.test", ManagedRole.DRIVER, false, List.of())));

        assertThatThrownBy(() -> useCase.update("small", change(Plan.PERSONAL, null, null, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, rejected -> {
                    assertThat(rejected.reason()).isEqualTo(SubscriptionRejected.Reason.REMOVE_USERS_FIRST);
                    assertThat(rejected.details()).containsEntry("removeFirst", 1);
                });
        verify(subscriptions, never()).applyLockedChange(any(), any());
    }

    @Test
    void gpsVehiclesCannotBecomePhoneVehiclesWhileTheyAreRegistered() {
        when(subscriptions.findBySubject("admin-a"))
                .thenReturn(Optional.of(subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8)));
        when(registry.countGpsByAccount(accountId, null)).thenReturn(8);

        assertThatThrownBy(() -> useCase.update("admin-a", change(null, 10, 0, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, rejected -> {
                    assertThat(rejected.reason()).isEqualTo(SubscriptionRejected.Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejected.details()).containsEntry("registeredGps", 8).containsEntry("removeFirst", 8);
                });
    }

    @Test
    void cancelWithoutAStripeSubscriptionIsRejectedInsteadOfDoingNothing() {
        when(subscriptions.findBySubject("legacy")).thenReturn(Optional.of(
                new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8, null, null, null)));

        assertThatThrownBy(() -> useCase.update("legacy", change(null, null, null, true)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, r -> assertThat(r.reason())
                        .isEqualTo(SubscriptionRejected.Reason.NO_SUBSCRIPTION));
    }

    @Test
    void payingForFewerVehiclesThanRegisteredIsRejectedWithWhatToRemove() {
        Subscription active = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 8);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(active));
        when(registry.countByAccount(accountId)).thenReturn(10);

        assertThatThrownBy(() -> useCase.update("admin-a", change(Plan.PERSONAL, 1, 0, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, rejected -> {
                    assertThat(rejected.reason()).isEqualTo(SubscriptionRejected.Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejected.details()).containsEntry("registered", 10)
                            .containsEntry("vehicles", 1)
                            .containsEntry("removeFirst", 9);
                });
        verify(subscriptions, never()).save(any());
    }

    @Test
    void downgradeIsRejectedInsideTheLockWhenATotalVehicleWasRegisteredInBetween() {
        Subscription active = subscription(Plan.FLEET, AccountStatus.ACTIVE, 4, 0);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(active));
        when(registry.countByAccount(accountId)).thenReturn(3, 4);
        when(registry.countGpsByAccount(accountId, null)).thenReturn(0);
        lockedRowIs(active);

        assertThatThrownBy(() -> useCase.update("admin-a", change(Plan.FLEET, 3, 0, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, rejected -> {
                    assertThat(rejected.reason()).isEqualTo(SubscriptionRejected.Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejected.details()).containsEntry("registered", 4)
                            .containsEntry("vehicles", 3)
                            .containsEntry("removeFirst", 1);
                });
        assertThat(gateway.subscriptionUpdates).isEmpty();
    }

    @Test
    void downgradeIsRejectedInsideTheLockWhenAGpsVehicleWasRegisteredInBetween() {
        Subscription active = subscription(Plan.FLEET, AccountStatus.ACTIVE, 2, 2);
        when(subscriptions.findBySubject("admin-a")).thenReturn(Optional.of(active));
        when(registry.countByAccount(accountId)).thenReturn(3);
        when(registry.countGpsByAccount(accountId, null)).thenReturn(1, 2);
        lockedRowIs(active);

        assertThatThrownBy(() -> useCase.update("admin-a", change(Plan.FLEET, 2, 1, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, rejected -> {
                    assertThat(rejected.reason()).isEqualTo(SubscriptionRejected.Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejected.details()).containsEntry("registeredGps", 2)
                            .containsEntry("gpsVehicles", 1)
                            .containsEntry("removeFirst", 1);
                });
        assertThat(gateway.subscriptionUpdates).isEmpty();
    }

    @Test
    void activeAccountWithoutAStripeSubscriptionPaysWithASubscriptionCheckout() {
        Subscription legacy = new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE, null,
                2, 8, null, null, null);
        when(subscriptions.findBySubject("legacy")).thenReturn(Optional.of(legacy));
        when(subscriptions.findAdminEmail("legacy")).thenReturn(Optional.of("ana@acme.test"));

        var result = useCase.update("legacy", change(Plan.BUSINESS, null, null, false));

        // Review 4: an account from before Stripe has no subscription to differ against; it must
        // start a subscription checkout, not a one-time payment.
        assertThat(result.checkoutUrl()).isNotBlank();
        assertThat(gateway.checkouts).singleElement().satisfies(request -> {
            assertThat(request.subscription()).isTrue();
            assertThat(request.customerEmail()).isEqualTo("ana@acme.test");
            assertThat(request.plan()).isEqualTo(Plan.BUSINESS);
            assertThat(request.phoneVehicles()).isEqualTo(2);
            assertThat(request.gpsVehicles()).isEqualTo(8);
            assertThat(request.amount()).isEqualByComparingTo("142"); // it already owns the 8 devices
            assertThat(request.newGpsDevices()).isZero();
        });
        verify(subscriptions, never()).save(any());
    }

    /** The locked row holds {@code latest}; the reference gets what the change saves. */
    private AtomicReference<Subscription> lockedRowIs(Subscription latest) {
        AtomicReference<Subscription> saved = new AtomicReference<>();
        when(subscriptions.applyLockedChange(eq(accountId), any())).thenAnswer(invocation -> {
            Function<Subscription, Subscription> change = invocation.getArgument(1);
            saved.set(change.apply(latest));
            return true;
        });
        return saved;
    }

    private Subscription subscription(Plan plan, AccountStatus status, int phone, int gps) {
        return new Subscription(accountId, plan, status, null, phone, gps,
                status == AccountStatus.PENDING_PAYMENT ? null : "cus_1",
                status == AccountStatus.PENDING_PAYMENT ? null : "sub_1", null);
    }

    private static ManageSubscriptionUseCase.Change change(
            Plan plan, Integer phone, Integer gps, boolean cancel) {
        return new ManageSubscriptionUseCase.Change(plan, phone, gps, cancel);
    }
}
