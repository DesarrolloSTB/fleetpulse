package com.fleetpulse.spike;

import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST: one fake vehicle with the same shape as GET /api/v1/vehicles in the FTW-16 contract. */
@RestController
public class VehicleRestController {

    record LiveState(boolean online, double lat, double lon, double speed, Instant recordedAt) {}

    record Vehicle(String id, String plate, String model, LiveState live) {}

    @GetMapping("/api/v1/vehicles")
    List<Vehicle> vehicles() {
        var live = new LiveState(true, -0.1807, -78.4678, 42.0, Instant.now());
        return List.of(new Vehicle("1", "PBA-1234", "Hino 300", live));
    }
}
