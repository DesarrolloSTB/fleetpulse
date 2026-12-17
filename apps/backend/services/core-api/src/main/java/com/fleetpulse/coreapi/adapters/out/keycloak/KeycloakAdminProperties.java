package com.fleetpulse.coreapi.adapters.out.keycloak;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the Keycloak Admin REST API is and the confidential client core-api uses (FTW-117). */
@ConfigurationProperties("fleetpulse.keycloak")
record KeycloakAdminProperties(String adminUrl, String realm, String clientId, String clientSecret) {
}
