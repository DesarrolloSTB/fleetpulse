package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.usecase.ListVisibleVehiclesUseCase;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

/**
 * Unit tests of the controller (FTW-55): the method is called directly, without Spring MVC or
 * security filters. The use case returns one vehicle and no live state.
 */
class VehiclesControllerTest {

    private final VehiclesController controller = new VehiclesController(new ListVisibleVehiclesUseCase(
            subject -> List.of(new VehicleSummary(UUID.randomUUID(), "A-001", VehicleType.PICKUP, "Hilux",
                    UUID.randomUUID(), "Carlos", "+593991112222", null,
                    new GpsDeviceInfo("111", "PHONE", "INSTALLED"))),
            (id, now) -> Optional.empty(),
            Clock.systemUTC()), null, null, null, null, null, null, null, null, null, null);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void tokenWithoutSubjectIsUnauthorized() {
        signIn(null);
        assertUnauthorized();
    }

    @Test
    void tokenWithBlankSubjectIsUnauthorized() {
        signIn(" ");
        assertUnauthorized();
    }

    @Test
    void vehicleWithoutLiveStateIsReturnedWithoutLive() {
        signIn("admin-a");

        assertThat(controller.listVehicles(null).getBody()).singleElement().satisfies(vehicle -> {
            assertThat(vehicle.getPlate()).isEqualTo("A-001");
            assertThat(vehicle.getDriverName()).isEqualTo("Carlos");
            assertThat(vehicle.getDriverPhone()).isEqualTo("+593991112222");
            assertThat(vehicle.getDevice().getType().getValue()).isEqualTo("PHONE");
            assertThat(vehicle.getLive()).isNull();
        });
    }

    private void assertUnauthorized() {
        assertThatThrownBy(() -> controller.listVehicles(null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    private static void signIn(String subject) {
        // A Jwt needs at least one claim; "scope" stands in when the subject is missing.
        Jwt.Builder builder = Jwt.withTokenValue("test-token").header("alg", "RS256").claim("scope", "fleet");
        Jwt token = subject == null ? builder.build() : builder.subject(subject).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }
}
