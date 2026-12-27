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
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Create, list and revoke vehicle share links (FTW-179, US-09).
 *
 * <p>Admins can manage links for any vehicle of their account; drivers and vehicle owners only for
 * their assigned vehicles and only when the admin lets them share a private link. Vehicles outside the
 * caller's visibility return 404.
 */
public class ManageVehicleShareLinksUseCase {
    private static final SecureRandom RANDOM = new SecureRandom();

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

    public List<VehicleShareLink> list(String subject, UUID vehicleId) {
        authorize(subject, vehicleId, false);
        return shareLinks.listActiveByVehicle(vehicleId, Instant.now(clock));
    }

    public VehicleShareLink create(String subject, UUID vehicleId, Instant expiresAt) {
        UserProfile profile = authorize(subject, vehicleId, true);
        if (expiresAt == null || !expiresAt.isAfter(Instant.now(clock))) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.INVALID_EXPIRY);
        }
        VehicleShareLink link = shareLinks.save(vehicleId, tokenGenerator.get(), expiresAt, profile.userId());
        audit.accept(AuditEvent.of(profile.accountId(), subject, Action.SHARE_LINK_CREATED, link.id()));
        return link;
    }

    public void revoke(String subject, UUID vehicleId, UUID linkId) {
        UserProfile profile = authorize(subject, vehicleId, true);
        if (!shareLinks.revoke(vehicleId, linkId)) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.LINK_NOT_FOUND);
        }
        audit.accept(AuditEvent.of(profile.accountId(), subject, Action.SHARE_LINK_REVOKED, linkId));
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
            LINK_NOT_FOUND
        }
    }
}
