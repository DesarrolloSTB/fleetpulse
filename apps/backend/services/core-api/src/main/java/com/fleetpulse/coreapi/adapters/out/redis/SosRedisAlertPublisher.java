package com.fleetpulse.coreapi.adapters.out.redis;

import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Publishes SOS alerts to {@code account.{id}.alerts} in Redis (FTW-186). */
@Component
public class SosRedisAlertPublisher implements AlertPublisherPort {
    private static final JsonMapper JSON = new JsonMapper();
    private final StringRedisTemplate redis;

    public SosRedisAlertPublisher(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void publishSos(SosAlert alert) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", alert.id().toString());
        payload.put("accountId", alert.accountId().toString());
        payload.put("vehicleId", alert.vehicleId().toString());
        if (alert.ownerId() != null) {
            payload.put("ownerId", alert.ownerId().toString());
        }
        payload.put("type", "SOS");
        payload.put("startedAt", alert.startedAt().toString());
        payload.put("sentAt", alert.sentAt().toString());
        payload.put("receivedAt", alert.receivedAt().toString());
        if (alert.closedAt() != null) {
            payload.put("closedAt", alert.closedAt().toString());
        }
        if (alert.lat() != null && alert.lon() != null) {
            payload.put("lat", alert.lat());
            payload.put("lon", alert.lon());
        }
        if (alert.positionAt() != null) {
            payload.put("positionAt", alert.positionAt().toString());
        }
        redis.convertAndSend("account." + alert.accountId() + ".alerts", JSON.writeValueAsString(payload));
    }
}
