package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.ManageSubscriptionUseCase;
import com.fleetpulse.coreapi.application.usecase.RegisterVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.SubscriptionRejected;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-234: a vehicle registered between the first count and the lock rejects the downgrade. */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class DowngradeLimitConcurrencyPostgresTests {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Autowired
    private ManageSubscriptionUseCase manageSubscription;
    @Autowired
    private RegisterVehicleUseCase registerVehicle;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private PaymentGateway gateway;

    private VehicleFixtures f;

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM payment").update();
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();
        f = VehicleFixtures.seed(jdbc);
        // VehicleFixtures seeds 3 vehicles on accountA (1 GPS); allow 4 total so 1 slot is free.
        jdbc.sql("""
                UPDATE account
                SET plan = 'FLEET', phone_vehicles = 3, gps_vehicles = 1,
                    stripe_customer_id = 'cus_1', stripe_subscription_id = 'sub_1',
                    open_checkout_session_id = 'cs_open_1'
                WHERE id = ?
                """).param(f.accountA).update();
    }

    @Test
    void vehicleRegisteredBetweenInitialCheckAndAccountLockRejectsDowngrade() {
        when(gateway.openCheckoutUrl("cs_open_1")).thenReturn("https://checkout.stripe.test/open");
        doAnswer(invocation -> {
            registerVehicle.register("admin-a", new NewVehicle(
                    "PAA-0001", VehicleType.CAR, "Sedan", null, List.of(), null, "PHONE"));
            return null;
        }).when(gateway).expireCheckout("cs_open_1");

        assertThatThrownBy(() -> manageSubscription.update("admin-a",
                new ManageSubscriptionUseCase.Change(Plan.FLEET, 2, 1, false)))
                .isInstanceOfSatisfying(SubscriptionRejected.class, rejected ->
                        assertThat(rejected.reason()).isEqualTo(SubscriptionRejected.Reason.PLAN_LIMIT_REACHED));

        verify(gateway, never()).updateSubscriptionItems(any(), any(), anyInt(), anyInt());
        assertThat(jdbc.sql("SELECT phone_vehicles FROM account WHERE id = ?")
                .param(f.accountA).query(Integer.class).single()).isEqualTo(3);
        assertThat(jdbc.sql("SELECT count(*) FROM vehicle WHERE account_id = ? AND state = 'ACTIVE'")
                .param(f.accountA).query(Long.class).single()).isEqualTo(4);
    }
}
