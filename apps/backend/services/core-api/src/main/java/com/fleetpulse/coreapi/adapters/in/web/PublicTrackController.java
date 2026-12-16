package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.PublicApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Plan;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PlanCode;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PublicTrack;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkGoneException;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkNotFoundException;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer tracking link, without a Keycloak token (contract {@code paths/public.yaml#/track}).
 * The token in the path is the only credential, so 404 and 410 never say more than the code.
 * The other public operations (signup, plans, payments, positions, route) answer 501.
 */
@RestController
class PublicTrackController implements PublicApi {

    private final ResolvePublicTrackUseCase resolvePublicTrack;

    PublicTrackController(ResolvePublicTrackUseCase resolvePublicTrack) {
        this.resolvePublicTrack = resolvePublicTrack;
    }

    @Override
    public ResponseEntity<List<Plan>> listPlans() {
        List<Plan> plans = Arrays.stream(com.fleetpulse.coreapi.domain.account.Plan.values())
                .map(plan -> new Plan()
                        .code(PlanCode.fromValue(plan.name()))
                        .monthlyPrice(plan.monthlyPrice())
                        .maxVehicles(plan.maxVehicles().getAsInt())
                        .historyDays(Plan.HistoryDaysEnum.fromValue(plan.historyDays())))
                .toList();
        return ResponseEntity.ok(plans);
    }

    /** {@code no-store}: the body is a live location, so no shared cache may keep or replay it. */
    @Override
    public ResponseEntity<PublicTrack> getPublicTrack(String token) {
        ResolvePublicTrackUseCase.PublicTrack track = resolvePublicTrack.execute(token);
        ShareLink link = track.link();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new PublicTrack()
                .kind(PublicTrack.KindEnum.fromValue(link.kind()))
                .plate(link.plate())
                .tripStatus(link.tripStatus() == null ? null : PublicTrack.TripStatusEnum.fromValue(link.tripStatus()))
                .expiresAt(link.expiresAt().atOffset(ZoneOffset.UTC))
                .live(VehicleMapper.toLiveState(track.live())));
    }

    @ExceptionHandler(LinkNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("LINK_NOT_FOUND", "This tracking link does not exist"));
    }

    @ExceptionHandler(LinkGoneException.class)
    ResponseEntity<ErrorResponse> gone(LinkGoneException error) {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(new ErrorResponse(error.reason().name(), "This tracking link is no longer available"));
    }
}
