package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.PublicApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Plan;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PlanCode;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PublicTrack;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SignupInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SignupResult;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkGoneException;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkNotFoundException;
import com.fleetpulse.coreapi.application.usecase.SignupRejected;
import com.fleetpulse.coreapi.application.usecase.SignupUseCase;
import com.fleetpulse.coreapi.domain.account.SignupCommand;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public endpoints without a Keycloak token (contract {@code paths/public.yaml}):
 * plans, sign-up, and customer tracking link.
 */
@RestController
class PublicTrackController implements PublicApi {

    private static final Logger log = LoggerFactory.getLogger(PublicTrackController.class);

    private final ResolvePublicTrackUseCase resolvePublicTrack;
    private final SignupUseCase signupUseCase;

    PublicTrackController(ResolvePublicTrackUseCase resolvePublicTrack, SignupUseCase signupUseCase) {
        this.resolvePublicTrack = resolvePublicTrack;
        this.signupUseCase = signupUseCase;
    }

    @Override
    @PreAuthorize("permitAll()")
    public ResponseEntity<List<Plan>> listPlans() {
        List<Plan> plans = Arrays.stream(com.fleetpulse.coreapi.domain.account.Plan.values())
                .map(plan -> new Plan()
                        .code(PlanCode.fromValue(plan.name()))
                        .phoneMonthlyPrice(plan.phoneMonthlyPrice())
                        .gpsMonthlyPrice(plan.gpsMonthlyPrice())
                        .maxVehicles(plan.maxVehicles().getAsInt())
                        .historyDays(Plan.HistoryDaysEnum.fromValue(plan.historyDays())))
                .toList();
        return ResponseEntity.ok(plans);
    }

    @Override
    @PreAuthorize("permitAll()")
    public ResponseEntity<SignupResult> signup(SignupInput input) {
        var command = new SignupCommand(
                input.getAccountName(),
                com.fleetpulse.coreapi.domain.account.Plan.valueOf(input.getPlan().getValue()),
                input.getAdminName(),
                input.getEmail(),
                input.getPassword(),
                input.getGpsVehicles(),
                input.getPhoneVehicles(),
                input.getContactPhone(),
                input.getCity());
        UUID accountId = signupUseCase.signup(command);
        log.info("Account signed up accountId={} plan={}", accountId, command.plan());
        return ResponseEntity.status(HttpStatus.CREATED).body(new SignupResult(accountId));
    }

    /** {@code no-store}: the body is a live location, so no shared cache may keep or replay it. */
    @Override
    @PreAuthorize("permitAll()")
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

    @ExceptionHandler(SignupRejected.class)
    ResponseEntity<ErrorResponse> signupRejected(SignupRejected rejection) {
        log.info("Signup rejected reason={}", rejection.reason());
        return switch (rejection.reason()) {
            case EMAIL_TAKEN -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ErrorResponse(rejection.reason().name(), "The email is already registered"));
            case CONTACT_REQUIRED -> ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(rejection.reason().name(),
                            "Contact phone and city are required when ordering GPS devices"));
            case INVALID_VEHICLE_COUNT -> ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(rejection.reason().name(),
                            "Vehicle count must be between 1 and the plan limit", rejection.details()));
        };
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
