package com.fleetpulse.coreapi.adapters.out.keycloak;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.usecase.UserManagementRejected;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Keycloak Admin REST API with the {@code fleetpulse-backend} service account (client
 * credentials). A new token per operation: users are managed a few times a day, so no cache.
 */
@Component
@EnableConfigurationProperties(KeycloakAdminProperties.class)
class KeycloakAdminAdapter implements IdentityProviderPort {

    private static final Logger log = LoggerFactory.getLogger(KeycloakAdminAdapter.class);

    private final RestClient http;
    private final KeycloakAdminProperties keycloak;

    KeycloakAdminAdapter(KeycloakAdminProperties keycloak) {
        var httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var requests = new JdkClientHttpRequestFactory(httpClient);
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().baseUrl(keycloak.adminUrl()).requestFactory(requests).build();
        this.keycloak = keycloak;
    }

    @Override
    public String createUser(String name, String email, ManagedRole role, String temporaryPassword) {
        return createKeycloakUser(name, email, role.name(), temporaryPassword, true);
    }

    @Override
    public String createAdminUser(String name, String email, String password) {
        return createKeycloakUser(name, email, "ACCOUNT_ADMIN", password, false);
    }

    private String createKeycloakUser(String name, String email, String roleName, String password, boolean temporary) {
        String token = accessToken();
        Map<String, Object> user = Map.of(
                "username", email, "email", email, "firstName", firstName(name), "lastName", lastName(name), "enabled", true,
                "credentials", List.of(Map.of("type", "password", "value", password, "temporary", temporary)));
        URI location = http.post().uri("/admin/realms/{realm}/users", keycloak.realm())
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .onStatus(status -> status.isSameCodeAs(HttpStatus.CONFLICT), (request, response) -> {
                    throw new UserManagementRejected(UserManagementRejected.Reason.EMAIL_TAKEN);
                })
                .toBodilessEntity()
                .getHeaders().getLocation();
        String userId = location.getPath().substring(location.getPath().lastIndexOf('/') + 1);
        try {
            giveRealmRole(token, userId, roleName);
        } catch (RuntimeException e) {
            log.warn("Could not assign Keycloak role {} to user {}", roleName, userId);
            try {
                deleteUser(userId);
            } catch (RuntimeException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw e;
        }
        return userId;
    }

    @Override
    public void updateUser(String userId, String name, String email) {
        http.put().uri("/admin/realms/{realm}/users/{id}", keycloak.realm(), userId)
                .headers(h -> h.setBearerAuth(accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "firstName", firstName(name), "lastName", lastName(name)))
                .retrieve()
                .onStatus(status -> status.isSameCodeAs(HttpStatus.CONFLICT), (request, response) -> {
                    throw new UserManagementRejected(UserManagementRejected.Reason.EMAIL_TAKEN);
                })
                .toBodilessEntity();
    }

    @Override
    public void resetPassword(String userId, String temporaryPassword) {
        http.put().uri("/admin/realms/{realm}/users/{id}/reset-password", keycloak.realm(), userId)
                .headers(h -> h.setBearerAuth(accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "password", "value", temporaryPassword, "temporary", true))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void deleteUser(String userId) {
        http.delete().uri("/admin/realms/{realm}/users/{id}", keycloak.realm(), userId)
                .headers(h -> h.setBearerAuth(accessToken()))
                .retrieve()
                .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (request, response) ->
                        log.debug("Keycloak user {} is already absent", userId))
                .toBodilessEntity();
    }

    private void giveRealmRole(String token, String userId, String roleName) {
        Map<?, ?> realmRole = http.get().uri("/admin/realms/{realm}/roles/{role}", keycloak.realm(), roleName)
                .headers(h -> h.setBearerAuth(token))
                .retrieve()
                .body(Map.class);
        http.post().uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", keycloak.realm(), userId)
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(List.of(realmRole))
                .retrieve()
                .toBodilessEntity();
    }

    /** Without a last name Keycloak stops the first login to ask for it, before the payment (FTW-283). */
    private static String lastName(String name) {
        String full = name.strip();
        return full.substring(full.lastIndexOf(' ') + 1);
    }

    private static String firstName(String name) {
        String full = name.strip();
        int space = full.lastIndexOf(' ');
        return space < 0 ? full : full.substring(0, space);
    }

    private String accessToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", keycloak.clientId());
        form.add("client_secret", keycloak.clientSecret());
        Map<?, ?> token = http.post().uri("/realms/{realm}/protocol/openid-connect/token", keycloak.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
        return (String) token.get("access_token");
    }
}
