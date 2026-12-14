package com.fleetpulse.gpsgateway.adapters.in.web;

import com.fleetpulse.gpsgateway.application.usecase.IngestOsmandPositionUseCase;
import com.fleetpulse.gpsgateway.application.usecase.UnknownImeiException;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * OsmAnd protocol (Traccar Client), contract {@code paths/devices.yaml#/osmand}: the data comes in
 * the query string. Traccar Client sends POST, other OsmAnd clients send GET. No JWT: the IMEI must
 * belong to a registered device, and the gateway rate-limits per IMEI.
 */
@RestController
public class OsmandController {
    public static final String PATH = "/api/osmand";

    private final IngestOsmandPositionUseCase ingest;

    public OsmandController(IngestOsmandPositionUseCase ingest) {
        this.ingest = ingest;
    }

    @RequestMapping(path = {PATH, PATH + "/"}, method = {RequestMethod.GET, RequestMethod.POST})
    ResponseEntity<Void> position(@RequestParam String id, @RequestParam double lat, @RequestParam double lon,
                                  @RequestParam long timestamp, @RequestParam(required = false) Double speed,
                                  @RequestParam(required = false) Double bearing) {
        ingest.execute(id, lat, lon, timestamp, speed, bearing);
        return ResponseEntity.ok().build();
    }

    @ExceptionHandler(InvalidPositionException.class)
    ResponseEntity<Map<String, String>> invalidPosition(InvalidPositionException error) {
        return invalid(error.getMessage());
    }

    /** Fixed text: the framework message would echo the raw input and Java types. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<Map<String, String>> missingParameter(MissingServletRequestParameterException error) {
        return invalid("Missing parameter '" + error.getParameterName() + "'");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, String>> malformedParameter(MethodArgumentTypeMismatchException error) {
        return invalid("Parameter '" + error.getName() + "' is not a number");
    }

    private static ResponseEntity<Map<String, String>> invalid(String message) {
        return ResponseEntity.badRequest().body(Map.of("code", "INVALID_POSITION", "message", message));
    }

    @ExceptionHandler(UnknownImeiException.class)
    ResponseEntity<Map<String, String>> unknownDevice() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("code", "DEVICE_NOT_FOUND", "message", "No registered device has this IMEI"));
    }
}
