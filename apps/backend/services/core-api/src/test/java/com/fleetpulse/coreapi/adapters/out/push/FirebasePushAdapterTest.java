package com.fleetpulse.coreapi.adapters.out.push;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.PhoneAlert;
import com.fleetpulse.coreapi.domain.sos.PushResult;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** What core-api sends to Firebase, with a false local server and a key made here (FTW-120). */
class FirebasePushAdapterTest {
    private static final UUID ALERT = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final PhoneAlert OPEN =
            new PhoneAlert(ALERT, AlertType.MOVED, VEHICLE, "ABC-1234", true, true, List.of("phone"));

    private final List<String> requests = new ArrayList<>();
    private int status = 200;
    private String answer = "{}";
    private HttpServer server;
    private String url;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/token", exchange -> {
            byte[] token = "{\"access_token\":\"a-token\",\"expires_in\":3600,\"token_type\":\"Bearer\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, token.length);
            exchange.getResponseBody().write(token);
            exchange.close();
        });
        server.createContext("/v1/", exchange -> {
            requests.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("Authorization"));
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        url = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void anOpenSosIsUrgentAndHasNoPosition() throws Exception {
        assertThat(adapter().send("the-phone", OPEN)).isEqualTo(PushResult.SENT);

        assertThat(requests.getFirst()).isEqualTo("/v1/projects/a-project/messages:send Bearer a-token");
        JsonNode message = new JsonMapper().readTree(requests.getLast()).get("message");
        assertThat(message.get("fid").asString()).isEqualTo("the-phone");
        assertThat(message.get("data")).isEqualTo(new JsonMapper().readTree("""
                {"type":"MOVED","open":"true","alertId":"%s","vehicleId":"%s","plate":"ABC-1234","watched":"true"}
                """.formatted(ALERT, VEHICLE)));
        assertThat(message.get("android").get("priority").asString()).isEqualTo("HIGH");
        assertThat(message.get("android").get("collapse_key").asString()).isEqualTo(ALERT.toString());
        assertThat(message.has("notification")).isFalse();
    }

    @Test
    void anAttendedSosIsNotUrgent() throws Exception {
        adapter().send("the-phone", new PhoneAlert(ALERT, AlertType.SOS, VEHICLE, "ABC-1234", false, false, List.of()));

        JsonNode message = new JsonMapper().readTree(requests.getLast()).get("message");
        assertThat(message.get("data").get("open").asString()).isEqualTo("false");
        assertThat(message.get("android").get("priority").asString()).isEqualTo("NORMAL");
    }

    @ParameterizedTest
    @CsvSource({"404,UNREGISTERED,GONE", "404,PROJECT_NOT_FOUND,FAILED", "400,INVALID_ARGUMENT,GONE",
            "403,SENDER_ID_MISMATCH,FAILED", "429,QUOTA_EXCEEDED,FAILED", "503,UNAVAILABLE,FAILED"})
    void readsTheAnswerOfFirebase(int code, String error, PushResult expected) throws Exception {
        status = code;
        answer = "{\"error\":{\"details\":[{\"errorCode\":\"" + error + "\"}]}}";

        assertThat(adapter().send("the-phone", OPEN)).isEqualTo(expected);
    }

    @Test
    void failsWithoutAnErrorWhenNobodyAnswers() throws Exception {
        FirebasePushAdapter adapter = adapter();
        server.stop(0);

        assertThat(adapter.send("the-phone", OPEN)).isEqualTo(PushResult.FAILED);
    }

    @Test
    void isOffWithoutTheKey() throws IOException {
        assertThat(new FirebasePushAdapter("", url).enabled()).isFalse();
    }

    private FirebasePushAdapter adapter() throws IOException, NoSuchAlgorithmException {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String key = Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        String account = """
                {"type":"service_account","project_id":"a-project","client_id":"1","client_email":"core-api@example.invalid",
                 "private_key_id":"1","private_key":"-----BEGIN PRIVATE KEY-----\\n%s\\n-----END PRIVATE KEY-----\\n",
                 "token_uri":"%s/token"}
                """.formatted(key, url);
        FirebasePushAdapter adapter = new FirebasePushAdapter(
                Base64.getEncoder().encodeToString(account.getBytes(StandardCharsets.UTF_8)), url);
        assertThat(adapter.enabled()).isTrue();
        return adapter;
    }
}
