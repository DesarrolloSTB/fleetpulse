package com.fleetpulse.gpsgateway.adapters.in.tcp;

import com.fleetpulse.gpsgateway.application.usecase.IngestTrackerDataUseCase;
import com.fleetpulse.gpsgateway.application.usecase.PressPanicButtonUseCase;
import com.fleetpulse.gpsgateway.application.usecase.UnknownImeiException;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.net.ProtocolException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One connected tracker: it remembers the IMEI of the login and the last known ignition. */
class Gt06Session {
    private static final Logger log = LoggerFactory.getLogger(Gt06Session.class);

    private final IngestTrackerDataUseCase ingest;
    private final PressPanicButtonUseCase panicButton;
    private @Nullable String imei;
    private @Nullable Boolean ignition;

    Gt06Session(IngestTrackerDataUseCase ingest, PressPanicButtonUseCase panicButton) {
        this.ingest = ingest;
        this.panicButton = panicButton;
    }

    /** Uses the data of a packet. A {@link ProtocolException} means that the connection must close. */
    void handle(Gt06Frame frame) throws ProtocolException {
        if (frame.type() == Gt06Frame.LOGIN) {
            imei = frame.imei();
        } else if (imei == null) {
            throw new ProtocolException("GT06 packet before the login");
        }
        // The log never shows the full IMEI.
        String lastDigits = imei.substring(imei.length() - 4);
        try {
            switch (frame.type()) {
                case Gt06Frame.LOGIN -> {
                    ingest.identify(imei);
                    log.info("GPS tracker connected, IMEI ending in {}", lastDigits);
                }
                case Gt06Frame.STATUS -> updateStatus(frame);
                case Gt06Frame.LOCATION -> publishPosition(frame);
                case Gt06Frame.ALARM -> {
                    log.info("GPS alarm {}, IMEI ending in {}", frame.alarmCode(), lastDigits);
                    // First of all: a wrong status or position must not lose it.
                    if (frame.isPanicButton()) {
                        panicButton.execute(imei, positionOrNull(frame));
                    }
                    updateStatus(frame);
                    publishPosition(frame);
                }
                default -> log.debug("GT06 packet of type {} ignored", frame.type());
            }
        } catch (UnknownImeiException e) {
            throw new ProtocolException("No registered device has the IMEI ending in " + lastDigits);
        } catch (InvalidPositionException e) {
            log.warn("Position rejected, IMEI ending in {}: {}", lastDigits, e.getMessage());
        }
    }

    private void updateStatus(Gt06Frame frame) throws ProtocolException {
        DeviceStatus status = frame.deviceStatus();
        ignition = status.ignition();
        ingest.status(imei, status);
    }

    private void publishPosition(Gt06Frame frame) throws ProtocolException {
        // Without the engine it would look like the status of a phone.
        if (ignition != null && Gt06Location.withoutFix(frame.content())) {
            ingest.status(imei, DeviceStatus.withoutSatellites(ignition));
        }
        ingest.position(position(frame));
    }

    private Position position(Gt06Frame frame) throws ProtocolException {
        Gt06Location location = Gt06Location.of(frame.content());
        return new Position(imei, location.lat(), location.lon(), location.recordedAt(),
                location.speedKmh(), location.course(), ignition, location.satellites(), null);
    }

    private @Nullable Position positionOrNull(Gt06Frame frame) throws ProtocolException {
        try {
            return position(frame);
        } catch (InvalidPositionException e) {
            return null;
        }
    }
}
