package com.fleetpulse.coreapi.adapters.out.push;

import com.fleetpulse.coreapi.application.port.out.PushPort;
import com.fleetpulse.coreapi.domain.sos.PushResult;
import com.fleetpulse.coreapi.domain.sos.SosCall;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Firebase Cloud Messaging, HTTP v1 API (FTW-120). It gets the plate, never the position. */
@Component
class FirebasePushAdapter implements PushPort {
    private static final Logger log = LoggerFactory.getLogger(FirebasePushAdapter.class);
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    private final RestClient client;
    private final @Nullable ServiceAccountCredentials key;

    FirebasePushAdapter(@Value("${FIREBASE_KEY_BASE64:}") String keyBase64,
                        @Value("${fleetpulse.push.url:https://fcm.googleapis.com}") String url) throws IOException {
        key = keyBase64.isBlank() ? null : ServiceAccountCredentials.fromStream(
                new ByteArrayInputStream(Base64.getDecoder().decode(keyBase64))).toBuilder().setScopes(List.of(SCOPE)).build();
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        requests.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(url).requestFactory(requests).build();
        if (key == null) log.info("FIREBASE_KEY_BASE64 is not set: an SOS does not ring on the phones");
    }

    @Override
    public boolean enabled() {
        return key != null;
    }

    @Override
    public PushResult send(String phoneId, SosCall call) {
        try {
            key.refreshIfExpired();
            client.post().uri("/v1/projects/{project}/messages:send", key.getProjectId())
                    .headers(headers -> headers.setBearerAuth(key.getAccessToken().getTokenValue()))
                    .body(Map.of("message", message(phoneId, call)))
                    .retrieve().toBodilessEntity();
            return PushResult.SENT;
        } catch (RestClientResponseException refused) {
            // 400 is an id that Firebase never gave: the rest of the message is always the same.
            if (refused.getStatusCode().value() == 400 || refused.getResponseBodyAsString().contains("UNREGISTERED")) {
                return PushResult.GONE;
            }
            log.warn("Firebase refused an SOS alert={} status={}", call.alertId(), refused.getStatusCode());
        } catch (IOException | RestClientException failure) {
            log.warn("Firebase did not answer alert={}", call.alertId(), failure);
        }
        return PushResult.FAILED;
    }

    /** With the same collapse key, a phone that was off gets only the last message of an SOS. */
    private static Map<String, Object> message(String phoneId, SosCall call) {
        String alert = call.alertId().toString();
        return Map.of(
                "fid", phoneId,
                "android", Map.of("priority", call.open() ? "HIGH" : "NORMAL", "ttl", "86400s", "collapse_key", alert),
                "data", Map.of("type", "SOS", "open", String.valueOf(call.open()), "alertId", alert,
                        "vehicleId", call.vehicleId().toString(), "plate", call.plate()));
    }
}
