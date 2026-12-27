package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.audit.AuditEvent.Action;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Create, list and revoke vehicle share links (FTW-179, US-09).
 *
 * <p>Admins can manage links for any vehicle of their account; drivers and vehicle owners only for
 * their assigned vehicles and only when the admin lets them share a private link. Vehicles outside the
 * caller's visibility return 404. An admin sees and removes the links of everybody, the others only their own (FTW-346).
 */
public class ManageVehicleShareLinksUseCase {
    private static final SecureRandom RANDOM = new SecureRandom();
    /** A trip that nobody marks as arrived does not leave its link open for ever. */
    private static final Duration LONGEST_TRIP = Duration.ofDays(30);

    private final Consumer<AuditEvent> audit;
    private final UserProfilePort profiles;
    private final VehicleCatalogPort vehicles;
    private final ShareLinkPort shareLinks;
    private final Clock clock;
    private final Supplier<String> tokenGenerator;

    public ManageVehicleShareLinksUseCase(
            UserProfilePort profiles,
            VehicleCatalogPort vehicles,
            ShareLinkPort shareLinks,
            Clock clock, Consumer<AuditEvent> audit) {
        this(profiles, vehicles, shareLinks, clock, ManageVehicleShareLinksUseCase::randomToken, audit);
    }

    ManageVehicleShareLinksUseCase(
            UserProfilePort profiles,
            VehicleCatalogPort vehicles,
            ShareLinkPort shareLinks,
            Clock clock,
            Supplier<String> tokenGenerator, Consumer<AuditEvent> audit) {
        this.audit = audit;
        this.profiles = profiles;
        this.vehicles = vehicles;
        this.shareLinks = shareLinks;
        this.clock = clock;
        this.tokenGenerator = tokenGenerator;
    }

    public Links list(String subject, UUID vehicleId) {
        UserProfile profile = authorize(subject, vehicleId, false);
        return new Links(profile.userId(), shareLinks.listActiveByVehicle(vehicleId, clock.instant(), ownerOf(profile)));
    }

    public VehicleShareLink create(String subject, UUID vehicleId, Instant expiresAt) {
        UserProfile profile = authorize(subject, vehicleId, true);
        if (!expiresAt.isAfter(clock.instant())) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.INVALID_EXPIRY);
        }
        return save(profile, subject, vehicleId, expiresAt, null);
    }

    /** The link ends when the trip of now arrives. Without a trip of now it follows the next one. */
    public VehicleShareLink createUntilArrival(String subject, UUID vehicleId) {
        UserProfile profile = authorize(subject, vehicleId, true);
        UUID route = shareLinks.findOpenRoute(vehicleId)
                .orElseThrow(() -> new ShareLinkRejected(ShareLinkRejected.Reason.NO_OPEN_TRIP));
        return save(profile, subject, vehicleId, clock.instant().plus(LONGEST_TRIP), route);
    }

    private VehicleShareLink save(UserProfile profile, String subject, UUID vehicleId, Instant expiresAt,
                                  @Nullable UUID untilRoute) {
        VehicleShareLink link = shareLinks.save(vehicleId, tokenGenerator.get(), expiresAt, profile.userId(), untilRoute);
        audit.accept(AuditEvent.of(profile.accountId(), subject, Action.SHARE_LINK_CREATED, link.id()));
        return link;
    }

    public void revoke(String subject, UUID vehicleId, UUID linkId) {
        UserProfile profile = authorize(subject, vehicleId, true);
        if (!shareLinks.revoke(vehicleId, linkId, ownerOf(profile))) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.LINK_NOT_FOUND);
        }
        audit.accept(AuditEvent.of(profile.accountId(), subject, Action.SHARE_LINK_REVOKED, linkId));
    }

    private static @Nullable UUID ownerOf(UserProfile profile) {
        return "ACCOUNT_ADMIN".equals(profile.role()) ? null : profile.userId();
    }

    private UserProfile authorize(String subject, UUID vehicleId, boolean write) {
        UserProfile profile = profiles.findBySubject(subject)
                .orElseThrow(() -> new ShareLinkRejected(ShareLinkRejected.Reason.NO_ACCOUNT));
        if (vehicles.findVisibleById(subject, vehicleId).isEmpty()) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.VEHICLE_NOT_FOUND);
        }
        if (!"ACCOUNT_ADMIN".equals(profile.role()) && !profile.permissions().sharePrivate()) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.SHARE_LINKS_NOT_ALLOWED);
        }
        if (write && !profile.accountStatus().allowsWrites()) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.ACCOUNT_READ_ONLY);
        }
        return profile;
    }

    public static String randomToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** The links that {@code userId} can see. */
    public record Links(UUID userId, List<VehicleShareLink> links) {
    }

    public static final class ShareLinkRejected extends RuntimeException {
        private final Reason reason;

        public ShareLinkRejected(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }

        public enum Reason {
            NO_ACCOUNT,
            VEHICLE_NOT_FOUND,
            SHARE_LINKS_NOT_ALLOWED,
            ACCOUNT_READ_ONLY,
            INVALID_EXPIRY,
            NO_OPEN_TRIP,
            LINK_NOT_FOUND
        }
    }
}
