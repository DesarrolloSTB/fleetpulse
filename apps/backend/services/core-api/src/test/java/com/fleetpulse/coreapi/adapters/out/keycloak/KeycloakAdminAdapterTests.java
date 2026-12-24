package com.fleetpulse.coreapi.adapters.out.keycloak;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;

/** FTW-117: Keycloak admin calls must time out instead of hanging inside a database transaction. */
class KeycloakAdminAdapterTests {
    @Test
    void deleteUserFailsWithinTenSecondsWhenKeycloakNeverAnswers() throws Exception {
        try (ServerSocket silent = new ServerSocket(0, 10, InetAddress.getLoopbackAddress())) {
            var adapter = new KeycloakAdminAdapter(new KeycloakAdminProperties(
                    "http://127.0.0.1:" + silent.getLocalPort(), "fleetpulse", "c", "s"));
            Assertions.assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
                try {
                    adapter.deleteUser("x");
                } catch (RestClientException expected) {
                    // a timeout is the right answer
                }
            });
        }
    }
}
