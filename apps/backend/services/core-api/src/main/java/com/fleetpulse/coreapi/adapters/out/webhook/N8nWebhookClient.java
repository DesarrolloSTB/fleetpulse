package com.fleetpulse.coreapi.adapters.out.webhook;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class N8nWebhookClient {
    private static final Logger log = LoggerFactory.getLogger(N8nWebhookClient.class);
    private final RestClient client;
    private final URI endpoint;
    private final String secret;

    public N8nWebhookClient(
            @Value("${N8N_WEBHOOK_URL:http://n8n:5678/webhook}") String webhookUrl,
            @Value("${N8N_WEBHOOK_SECRET:}") String secret) {
        this.secret = secret;
        endpoint = URI.create(webhookUrl.replaceAll("/+$", "") + "/fleetpulse-events");
        // n8n answers 404 to the HTTP/2 upgrade that the JDK client sends by default.
        var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2)).build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().requestFactory(requests).build();
    }

    @PostConstruct
    void logDisabled() {
        if (!enabled()) log.info("n8n event publisher is disabled; outbox events remain pending");
    }

    public boolean enabled() {
        return !secret.isBlank();
    }

    public void send(String payload) {
        byte[] body = payload.getBytes(StandardCharsets.UTF_8);
        client.post().uri(endpoint).contentType(MediaType.APPLICATION_JSON)
                .header("X-FleetPulse-Signature", "sha256=" + signature(body))
                .body(body).retrieve().toBodilessEntity();
    }

    private String signature(byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (NoSuchAlgorithmException | InvalidKeyException failure) {
            throw new IllegalStateException("Cannot sign outbox event", failure);
        }
    }
}
