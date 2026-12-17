package com.fleetpulse.spike;

import java.time.Instant;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends a fake position of vehicle 1 every second to /topic/vehicle.1.position. */
@Component
public class PositionPublisher {

    record Position(String vehicleId, double lat, double lon, double speed, Instant recordedAt) {}

    private final SimpMessagingTemplate messaging;
    private double lat = -0.1807;

    PositionPublisher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @Scheduled(fixedRate = 1000)
    void publish() {
        lat += 0.0001;
        messaging.convertAndSend("/topic/vehicle.1.position",
                new Position("1", lat, -78.4678, 42.0, Instant.now()));
    }
}
