package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.ShareLinksApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ShareLink;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ShareLinkInput;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase.ShareLinkRejected;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import java.net.URI;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

/** Share links of a vehicle: list, create and revoke. */
@RestController
class ShareLinksController implements ShareLinksApi {

    private static final Logger log = LoggerFactory.getLogger(ShareLinksController.class);

    private final ManageVehicleShareLinksUseCase shareLinks;

    ShareLinksController(ManageVehicleShareLinksUseCase shareLinks) {
        this.shareLinks = shareLinks;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<List<ShareLink>> listVehicleShareLinks(UUID vehicleId) {
        List<ShareLink> links = shareLinks.list(CurrentUser.subject(), vehicleId).stream()
                .map(ShareLinksController::toShareLink)
                .toList();
        return ResponseEntity.ok(links);
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<ShareLink> createVehicleShareLink(UUID vehicleId, ShareLinkInput shareLinkInput) {
        String subject = CurrentUser.subject();
        VehicleShareLink created = shareLinks.create(subject, vehicleId, shareLinkInput.getExpiresAt().toInstant());
        log.info("Share link created user={} vehicle={} link={}", subject, vehicleId, created.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(toShareLink(created));
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Void> revokeVehicleShareLink(UUID vehicleId, UUID linkId) {
        String subject = CurrentUser.subject();
        shareLinks.revoke(subject, vehicleId, linkId);
        log.info("Share link revoked user={} vehicle={} link={}", subject, vehicleId, linkId);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(ShareLinkRejected.class)
    ResponseEntity<ErrorResponse> shareLinkRejected(ShareLinkRejected rejection) {
        String code = rejection.reason().name();
        return switch (rejection.reason()) {
            case NO_ACCOUNT, SHARE_LINKS_NOT_ALLOWED, ACCOUNT_READ_ONLY ->
                ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse(code, "You are not allowed to manage share links"));
            case VEHICLE_NOT_FOUND, LINK_NOT_FOUND ->
                ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ErrorResponse(code, "Resource not found"));
            case INVALID_EXPIRY ->
                ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(new ErrorResponse(code, "expiresAt must be in the future"));
        };
    }

    private static ShareLink toShareLink(VehicleShareLink link) {
        return new ShareLink()
                .id(link.id())
                .token(link.token())
                .kind(ShareLink.KindEnum.fromValue(link.kind()))
                .url(URI.create("/track/" + link.token()))
                .expiresAt(link.expiresAt().atOffset(ZoneOffset.UTC))
                .revoked(link.revoked());
    }
}
