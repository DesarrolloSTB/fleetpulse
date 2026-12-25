package com.fleetpulse.gpsgateway.adapters.in.web;

import com.fleetpulse.gpsgateway.application.usecase.IngestPhonePositionsUseCase;
import com.fleetpulse.gpsgateway.application.usecase.RecordPhoneStopUseCase;
import com.fleetpulse.gpsgateway.application.usecase.TrackerUnauthorizedException;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Positions and stop time from the Android phone tracker, contract {@code paths/devices.yaml}. */
@RestController
public class TrackerController {
    public static final String PATH = "/api/v1/tracker/{imei}/positions";
    public static final String STOP_PATH = "/api/v1/tracker/{imei}/stop";
    private static final String TOKEN_HEADER = "X-Tracker-Token";
    private static final String STANDBY_HEADER = "X-Tracker-Standby";

    private final IngestPhonePositionsUseCase ingest;
    private final RecordPhoneStopUseCase stop;

    public TrackerController(IngestPhonePositionsUseCase ingest, RecordPhoneStopUseCase stop) {
        this.ingest = ingest;
        this.stop = stop;
    }

    @PostMapping(PATH)
    ResponseEntity<Void> positions(@PathVariable String imei,
                                   @RequestHeader(value = TOKEN_HEADER, required = false) @Nullable String token,
                                   @RequestBody List<PositionRequest> body) {
        List<Position> positions = new ArrayList<>(body.size());
        for (PositionRequest point : body) {
            positions.add(toPosition(imei, point));
        }
        Integer battery = body.isEmpty() ? null : body.getLast().battery();
        boolean inUse = ingest.execute(imei, token, positions, battery);
        return ResponseEntity.accepted().header(STANDBY_HEADER, String.valueOf(!inUse)).build();
    }

    @PostMapping(STOP_PATH)
    ResponseEntity<Void> stop(@PathVariable String imei,
                              @RequestHeader(value = TOKEN_HEADER, required = false) @Nullable String token,
                              @RequestBody @Nullable StopRequest body) {
        stop.execute(imei, token, body == null ? null : body.stoppedAt());
        return ResponseEntity.noContent().build();
    }

    private static Position toPosition(String imei, @Nullable PositionRequest input) {
        if (input == null || input.lat() == null || input.lon() == null) {
            throw new InvalidPositionException("lat and lon are required");
        }
        if (input.recordedAt() == null) {
            throw new InvalidPositionException("recordedAt is required");
        }
        if (input.battery() != null && (input.battery() < 0 || input.battery() > 100)) {
            throw new InvalidPositionException("battery must be between 0 and 100");
        }
        return new Position(imei, input.lat(), input.lon(), input.recordedAt(), input.speed(), input.heading(), null);
    }

    @ExceptionHandler(InvalidPositionException.class)
    ResponseEntity<Map<String, String>> invalidPosition(InvalidPositionException error) {
        return invalid(error.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unreadableBody() {
        return invalid("Invalid JSON body");
    }

    @ExceptionHandler(TrackerUnauthorizedException.class)
    ResponseEntity<Map<String, String>> unauthorized(TrackerUnauthorizedException error) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("code", "INVALID_TRACKER_TOKEN", "message", error.getMessage()));
    }

    private static ResponseEntity<Map<String, String>> invalid(String message) {
        return ResponseEntity.badRequest().body(Map.of("code", "INVALID_POSITION", "message", message));
    }

    record PositionRequest(@Nullable Double lat, @Nullable Double lon, @Nullable Double speed,
                           @Nullable Double heading, @Nullable Instant recordedAt, @Nullable Integer battery) {
    }

    record StopRequest(@Nullable Instant stoppedAt) {
    }
}
