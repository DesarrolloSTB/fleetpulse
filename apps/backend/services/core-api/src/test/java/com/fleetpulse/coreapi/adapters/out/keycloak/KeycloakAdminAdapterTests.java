package com.fleetpulse.coreapi.adapters.out.keycloak;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.client.RestClientException;

/** FTW-117: Keycloak admin calls must time out instead of hanging inside a database transaction. */
class KeycloakAdminAdapterTests {
    /** FTW-283: without a last name Keycloak asks for it in the first login. */
    @ParameterizedTest
    @CsvSource({"Ana María Pérez, Ana María, Pérez", "Ana, Ana, Ana"})
    void sendsAFirstAndALastName(String name, String firstName, String lastName) throws Exception {
        var body = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            boolean token = exchange.getRequestURI().getPath().endsWith("/token");
            String received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (!token) {
                body.set(received);
            }
            byte[] answer = "{\"access_token\":\"t\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        try {
            new KeycloakAdminAdapter(new KeycloakAdminProperties(
                    "http://127.0.0.1:" + server.getAddress().getPort(), "fleetpulse", "c", "s"))
                    .updateUser("x", name, "ana@acme.test");
        } finally {
            server.stop(0);
        }
        Assertions.assertTrue(body.get().contains("\"firstName\":\"" + firstName + "\""), body.get());
        Assertions.assertTrue(body.get().contains("\"lastName\":\"" + lastName + "\""), body.get());
    }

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
