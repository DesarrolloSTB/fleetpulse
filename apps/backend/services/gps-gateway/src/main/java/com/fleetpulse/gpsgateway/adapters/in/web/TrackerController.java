package com.fleetpulse.gpsgateway.adapters.in.web;

import com.fleetpulse.gpsgateway.application.usecase.AnswerAboardUseCase;
import com.fleetpulse.gpsgateway.application.usecase.IngestPhonePositionsUseCase;
import com.fleetpulse.gpsgateway.application.usecase.IngestPhonePositionsUseCase.Result;
import com.fleetpulse.gpsgateway.application.usecase.RecordPhoneStopUseCase;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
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
    public static final String ABOARD_PATH = "/api/v1/tracker/{imei}/aboard";
    static final String TOKEN_HEADER = "X-Tracker-Token";
    private static final String STANDBY_HEADER = "X-Tracker-Standby";
    private static final String QUESTION_HEADER = "X-Tracker-Question";

    private final IngestPhonePositionsUseCase ingest;
    private final RecordPhoneStopUseCase stop;
    private final AnswerAboardUseCase answer;

    public TrackerController(IngestPhonePositionsUseCase ingest, RecordPhoneStopUseCase stop,
                             AnswerAboardUseCase answer) {
        this.ingest = ingest;
        this.stop = stop;
        this.answer = answer;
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
        Result result = ingest.execute(imei, token, positions, battery);
        return ResponseEntity.accepted()
                .header(STANDBY_HEADER, String.valueOf(!result.inUse()))
                .header(QUESTION_HEADER, String.valueOf(result.question()))
                .build();
    }

    @PostMapping(STOP_PATH)
    ResponseEntity<Void> stop(@PathVariable String imei,
                              @RequestHeader(value = TOKEN_HEADER, required = false) @Nullable String token,
                              @RequestBody @Nullable StopRequest body) {
        stop.execute(imei, token, body == null ? null : body.stoppedAt());
        return ResponseEntity.noContent().build();
    }

    /** The driver tells if they travel in the vehicle (FTW-352). */
    @PostMapping(ABOARD_PATH)
    ResponseEntity<Void> aboard(@PathVariable String imei,
                                @RequestHeader(value = TOKEN_HEADER, required = false) @Nullable String token,
                                @RequestBody AboardRequest body) {
        answer.execute(imei, token, body.aboard());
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
        if (input.accuracy() != null && input.accuracy() < 0) {
            throw new InvalidPositionException("accuracy must not be negative");
        }
        return new Position(imei, input.lat(), input.lon(), input.recordedAt(), input.speed(), input.heading(), null,
                null, input.accuracy());
    }

    record PositionRequest(@Nullable Double lat, @Nullable Double lon, @Nullable Double speed,
                           @Nullable Double heading, @Nullable Instant recordedAt, @Nullable Integer battery,
                           @Nullable Double accuracy) {
    }

    record StopRequest(@Nullable Instant stoppedAt) {
    }

    record AboardRequest(@Nullable Boolean aboard) {
    }
}
