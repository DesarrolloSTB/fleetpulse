package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.application.port.out.ChannelAccessPort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FTW-60 criteria 2 and 4: plain Java, the two ports are lambdas. */
class AuthorizeChannelSubscriptionUseCaseTest {

    private static final UUID MY_VEHICLE = UUID.randomUUID();
    private static final UUID OTHER_VEHICLE = UUID.randomUUID();
    private static final UUID MY_ACCOUNT = UUID.randomUUID();
    private static final UUID OTHER_ACCOUNT = UUID.randomUUID();

    private final VehicleCatalogPort catalog = subject -> List.of(
            new VehicleSummary(MY_VEHICLE, "A-001", VehicleType.TRUCK, "Hino", null, List.of(), null));
    private final ChannelAccessPort access = new ChannelAccessPort() {
        @Override
        public boolean isAccountAdmin(String subject, UUID accountId) {
            return "admin".equals(subject) && accountId.equals(MY_ACCOUNT);
        }

        @Override
        public boolean isVehicleOwner(String subject, UUID vehicleId) {
            return "owner".equals(subject) && vehicleId.equals(MY_VEHICLE);
        }
    };
    private final AuthorizeChannelSubscriptionUseCase useCase =
            new AuthorizeChannelSubscriptionUseCase(catalog, access);

    @Test
    void vehicleChannelsFollowTheVehicleListRule() {
        assertThat(useCase.canSubscribe("user", "vehicle." + MY_VEHICLE + ".position")).isTrue();
        assertThat(useCase.canSubscribe("user", "vehicle." + MY_VEHICLE + ".commands")).isTrue();
        assertThat(useCase.canSubscribe("user", "vehicle." + OTHER_VEHICLE + ".position")).isFalse();
    }

    @Test
    void accountChannelsAreOnlyForTheAdminOfThatAccount() {
        assertThat(useCase.canSubscribe("admin", "account." + MY_ACCOUNT + ".positions")).isTrue();
        assertThat(useCase.canSubscribe("admin", "account." + MY_ACCOUNT + ".alerts")).isTrue();
        assertThat(useCase.canSubscribe("admin", "account." + MY_ACCOUNT + ".engine-requests")).isTrue();
        assertThat(useCase.canSubscribe("admin", "account." + OTHER_ACCOUNT + ".positions")).isFalse();
    }

    @Test
    void vehicleAlertsAreOnlyForTheOwnerOfThatVehicleAndAccountAlertsOnlyForAdmin() {
        assertThat(useCase.canSubscribe("admin", "account." + MY_ACCOUNT + ".alerts")).isTrue();
        assertThat(useCase.canSubscribe("owner", "account." + MY_ACCOUNT + ".alerts")).isFalse();
        assertThat(useCase.canSubscribe("owner", "vehicle." + MY_VEHICLE + ".alerts")).isTrue();
        assertThat(useCase.canSubscribe("other-owner", "vehicle." + MY_VEHICLE + ".alerts")).isFalse();
        assertThat(useCase.canSubscribe("owner", "vehicle." + OTHER_VEHICLE + ".alerts")).isFalse();
        assertThat(useCase.canSubscribe("driver", "vehicle." + MY_VEHICLE + ".alerts")).isFalse();
    }

    @Test
    void unknownOrMalformedChannelsAreRejected() {
        assertThat(useCase.canSubscribe("admin", "vehicle." + MY_VEHICLE + ".secrets")).isFalse();
        assertThat(useCase.canSubscribe("admin", "vehicle.not-a-uuid.position")).isFalse();
        assertThat(useCase.canSubscribe("admin", "account." + MY_ACCOUNT + ".positions.extra")).isFalse();
        assertThat(useCase.canSubscribe("admin", "anything")).isFalse();
    }
}
