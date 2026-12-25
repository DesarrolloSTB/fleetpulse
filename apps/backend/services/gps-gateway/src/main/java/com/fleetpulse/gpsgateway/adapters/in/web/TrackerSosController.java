package com.fleetpulse.gpsgateway.adapters.in.web;

import com.fleetpulse.gpsgateway.application.usecase.SendPhoneSosUseCase;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import com.fleetpulse.gpsgateway.domain.sos.PhoneSos;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** SOS from the notification of the phone GPS, contract {@code paths/devices.yaml}. */
@RestController
public class TrackerSosController {
    public static final String PATH = "/api/v1/tracker/{imei}/sos";

    private final SendPhoneSosUseCase sendSos;

    public TrackerSosController(SendPhoneSosUseCase sendSos) {
        this.sendSos = sendSos;
    }

    @PostMapping(PATH)
    @ResponseStatus(HttpStatus.ACCEPTED)
    void send(@PathVariable String imei,
              @RequestHeader(value = TrackerController.TOKEN_HEADER, required = false) @Nullable String token,
              @RequestBody SosRequest body) {
        sendSos.execute(imei, token, body.toSos(imei));
    }

    record SosRequest(@Nullable UUID clientId, @Nullable Instant sentAt,
                      @Nullable Double lat, @Nullable Double lon, @Nullable Instant positionAt) {

        PhoneSos toSos(String imei) {
            if (clientId == null || sentAt == null) {
                throw new InvalidPositionException("clientId and sentAt are required");
            }
            if (lat == null && lon == null) {
                return new PhoneSos(clientId, sentAt, null);
            }
            if (lat == null || lon == null || positionAt == null) {
                throw new InvalidPositionException("lat, lon and positionAt go together");
            }
            return new PhoneSos(clientId, sentAt, new Position(imei, lat, lon, positionAt, null, null, null));
        }
    }
}
