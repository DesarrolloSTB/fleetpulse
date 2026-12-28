package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.PublicApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Address;
import com.fleetpulse.coreapi.adapters.in.web.api.model.LineString;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PaymentEvent;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Plan;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PlanCode;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PublicTrack;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SignupInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SignupResult;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleType;
import com.fleetpulse.coreapi.application.port.out.AddressPort;
import com.fleetpulse.coreapi.application.usecase.HandlePaymentEventUseCase;
import com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkGoneException;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkNotFoundException;
import com.fleetpulse.coreapi.application.usecase.SignupRejected;
import com.fleetpulse.coreapi.application.usecase.SignupUseCase;
import com.fleetpulse.coreapi.domain.account.SignupCommand;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

/**
 * Public endpoints without a Keycloak token (contract {@code paths/public.yaml}):
 * plans, sign-up, customer tracking link and the signed payment webhook.
 */
@RestController
class PublicTrackController implements PublicApi {

    private static final Logger log = LoggerFactory.getLogger(PublicTrackController.class);

    private final JsonMapper json;
    private final ResolvePublicTrackUseCase resolvePublicTrack;
    private final SignupUseCase signupUseCase;
    private final HandlePaymentEventUseCase handlePaymentEvent;
    private final AddressPort addresses;

    PublicTrackController(ResolvePublicTrackUseCase resolvePublicTrack, SignupUseCase signupUseCase,
                          HandlePaymentEventUseCase handlePaymentEvent, AddressPort addresses, JsonMapper json) {
        this.json = json;
        this.resolvePublicTrack = resolvePublicTrack;
        this.signupUseCase = signupUseCase;
        this.handlePaymentEvent = handlePaymentEvent;
        this.addresses = addresses;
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
        SignupUseCase.Result result = signupUseCase.signup(command);
        log.info("Account signed up accountId={} plan={}", result.accountId(), command.plan());
        return ResponseEntity.status(HttpStatus.CREATED).body(new SignupResult(result.accountId())
                .checkoutUrl(result.checkoutUrl() == null ? null : URI.create(result.checkoutUrl())));
    }

    /** {@code no-store}: the body is a live location, so no shared cache may keep or replay it. */
    @Override
    @PreAuthorize("permitAll()")
    public ResponseEntity<PublicTrack> getPublicTrack(String token) {
        ResolvePublicTrackUseCase.PublicTrack track = resolvePublicTrack.execute(token);
        ShareLink link = track.link();
        var live = VehicleMapper.toLiveState(track.live());
        // The state of the device is for the account only: a phone used as GPS belongs to the driver.
        if (live != null) live.battery(null).powered(null).mobileSignal(null);
        // The customer sees if it moves, but no hours. Only a private link says since when, and how good the signal is.
        if (live != null && track.details() == null) {
            live.gpsSignal(null);
            if (live.getMovement() != null) live.getMovement().since(null);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new PublicTrack()
                .kind(PublicTrack.KindEnum.fromValue(link.kind()))
                .plate(link.plate())
                .vehicleType(VehicleType.fromValue(link.vehicleType().name()))
                .tripStatus(link.tripStatus() == null ? null : PublicTrack.TripStatusEnum.fromValue(link.tripStatus()))
                .expiresAt(link.expiresAt().atOffset(ZoneOffset.UTC))
                .arrivedAt("ARRIVED".equals(link.tripStatus()) && link.arrivedAt() != null ? link.arrivedAt().atOffset(ZoneOffset.UTC) : null)
                .live(live)
                .details(PrivateTrackMapper.toDetails(track)));
    }

    @Override
    @PreAuthorize("permitAll()")
    public ResponseEntity<LineString> getPublicTrackRoute(String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(json.readValue(resolvePublicTrack.route(token, false), LineString.class));
    }

    @Override
    @PreAuthorize("permitAll()")
    public ResponseEntity<LineString> getPublicTrackPositions(String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(RouteMapper.toLineString(resolvePublicTrack.way(token)));
    }

    /** The customer does not send a position: a link only gives the streets of what it already shows (FTW-311). */
    @Override
    @PreAuthorize("permitAll()")
    public ResponseEntity<Address> getPublicTrackAddress(String token, String of) {
        var answer = new Address();
        double[] place = place(token, of);
        if (place != null) {
            var found = addresses.find(place[0], place[1]);
            answer.street(found.street()).nearPlace(found.nearPlace()).city(found.city());
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    private double @Nullable [] place(String token, String of) {
        if ("VEHICLE".equals(of)) {
            var live = resolvePublicTrack.execute(token).live();
            return live == null ? null : new double[] {live.lat(), live.lon()};
        }
        var points = json.readValue(resolvePublicTrack.route(token, of.startsWith("NEXT")), LineString.class).getCoordinates();
        var end = of.endsWith("ORIGIN") ? points.getFirst() : points.getLast();
        return new double[] {end.get(1).doubleValue(), end.get(0).doubleValue()};
    }

    /** The body is already bound for the contract but never trusted: Stripe verifies the raw bytes. */
    @Override
    @PreAuthorize("permitAll()")
    public ResponseEntity<Void> paymentWebhook(PaymentEvent paymentEvent) {
        HttpServletRequest request = ((ServletRequestAttributes)
                RequestContextHolder.currentRequestAttributes()).getRequest();
        Object rawBody = request.getAttribute(WebhookRawBodyFilter.RAW_BODY_ATTRIBUTE);
        String payload = rawBody instanceof byte[] bytes ? new String(bytes, StandardCharsets.UTF_8) : "";
        boolean applied = handlePaymentEvent.handle(payload, request.getHeader("Stripe-Signature"));
        log.info("Payment webhook processed applied={}", applied);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(PaymentWebhookRejected.class)
    ResponseEntity<ErrorResponse> webhookRejected(PaymentWebhookRejected rejection) {
        log.info("Payment webhook rejected reason={}", rejection.reason());
        String message = rejection.reason() == PaymentWebhookRejected.Reason.INVALID_SIGNATURE
                ? "Stripe signature is missing or invalid" : "Payment event is not valid";
        return ResponseEntity.badRequest()
                .body(new ErrorResponse(rejection.reason().name(), message));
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
        return ResponseEntity.status(HttpStatus.NOT_FOUND).cacheControl(CacheControl.noStore())
                .body(new ErrorResponse("LINK_NOT_FOUND", "This tracking link does not exist"));
    }

    @ExceptionHandler(LinkGoneException.class)
    ResponseEntity<ErrorResponse> gone(LinkGoneException error) {
        return ResponseEntity.status(HttpStatus.GONE).cacheControl(CacheControl.noStore())
                .body(new ErrorResponse(error.reason().name(), "This tracking link is no longer available"));
    }
}
