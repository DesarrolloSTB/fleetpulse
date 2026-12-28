package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PhoneLinkPort;
import com.fleetpulse.coreapi.domain.vehicle.PhoneLink;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

public class LinkVehiclePhoneUseCase {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final PhoneLinkPort phones;

    public LinkVehiclePhoneUseCase(PhoneLinkPort phones) {
        this.phones = phones;
    }

    public Optional<Credential> link(String subject, UUID vehicleId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return phones.link(subject, vehicleId, digest).map(id -> new Credential(id, token));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** Whose phone will stop if the user continues. Empty when the vehicle is not visible. */
    public Optional<PhoneLink> find(String subject, UUID vehicleId) {
        return phones.find(subject, vehicleId);
    }

    public record Credential(String deviceId, String trackerToken) {
        @Override
        public String toString() {
            return "Phone credential [redacted]";
        }
    }
}
