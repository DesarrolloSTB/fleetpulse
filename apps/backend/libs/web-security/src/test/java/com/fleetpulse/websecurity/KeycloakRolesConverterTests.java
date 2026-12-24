package com.fleetpulse.websecurity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** FTW-56 criterion 4: Keycloak realm roles become Spring authorities. */
class KeycloakRolesConverterTests {

    private final KeycloakRolesConverter converter = new KeycloakRolesConverter();

    @Test
    void mapsTheFleetPulseRolesIncludingSchedulerAndDropsUnknownRoles() {
        Jwt token = tokenWith(Map.of("roles", List.of(
                "ACCOUNT_ADMIN", "VEHICLE_OWNER", "DRIVER", "SCHEDULER", "offline_access", "UNKNOWN_ROLE")));

        assertThat(names(converter.convert(token)))
                .containsExactlyInAnyOrder(
                        "ROLE_ACCOUNT_ADMIN", "ROLE_VEHICLE_OWNER", "ROLE_DRIVER", "ROLE_SCHEDULER");
    }

    @Test
    void mapsTheThreeFleetPulseRoles() {
        Jwt token = tokenWith(Map.of("roles", List.of("ACCOUNT_ADMIN", "VEHICLE_OWNER", "DRIVER")));

        assertThat(names(converter.convert(token)))
                .containsExactlyInAnyOrder("ROLE_ACCOUNT_ADMIN", "ROLE_VEHICLE_OWNER", "ROLE_DRIVER");
    }

    @Test
    void ignoresTheDefaultKeycloakRoles() {
        Jwt token = tokenWith(Map.of("roles", List.of("DRIVER", "offline_access", "uma_authorization",
                "default-roles-fleetpulse")));

        assertThat(names(converter.convert(token))).containsExactly("ROLE_DRIVER");
    }

    @Test
    void givesNoAuthorityWhenTheTokenHasNoRealmRoles() {
        Jwt withoutRealmAccess = Jwt.withTokenValue("t").header("alg", "RS256").subject("user").build();

        assertThat(converter.convert(withoutRealmAccess)).isEmpty();
        assertThat(converter.convert(tokenWith(Map.of()))).isEmpty();
        assertThat(converter.convert(tokenWith(Map.of("roles", "ACCOUNT_ADMIN")))).isEmpty();
    }

    @Test
    void doesNotRepeatARoleListedTwice() {
        Jwt token = tokenWith(Map.of("roles", List.of("VEHICLE_OWNER", "VEHICLE_OWNER")));

        assertThat(names(converter.convert(token))).containsExactly("ROLE_VEHICLE_OWNER");
    }

    private static Jwt tokenWith(Map<String, Object> realmAccess) {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject("user")
                .claim("realm_access", realmAccess).build();
    }

    private static List<String> names(Collection<GrantedAuthority> authorities) {
        return authorities.stream().map(GrantedAuthority::getAuthority).toList();
    }
}
