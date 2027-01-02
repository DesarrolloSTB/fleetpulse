package com.fleetpulse.assistant.application.usecase;

import com.fleetpulse.assistant.application.port.out.FleetReadPort;
import com.fleetpulse.assistant.domain.mcp.AlertSnapshot;
import com.fleetpulse.assistant.domain.mcp.CallerContext;
import com.fleetpulse.assistant.domain.mcp.CallerRole;
import com.fleetpulse.assistant.domain.mcp.FleetToolException;
import com.fleetpulse.assistant.domain.mcp.FleetToolException.Reason;
import com.fleetpulse.assistant.domain.mcp.TripSnapshot;
import com.fleetpulse.assistant.domain.mcp.VehicleSnapshot;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * FTW-119: read-only Business fleet query use cases backing the future MCP tools.
 *
 * <p>Account, role, and plan are always resolved on the server from the JWT subject and never
 * accepted from the caller or LLM arguments.
 */
public class FleetMcpToolsUseCase {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 100;
    public static final int MAX_PLATE_LENGTH = 20;
    public static final int MAX_TYPE_LENGTH = 30;
    public static final int MAX_STATUS_LENGTH = 20;
    public static final Duration MAX_WINDOW = Duration.ofDays(90);

    private static final Set<String> ALLOWED_ALERT_TYPES = Set.of(
            "SOS", "OFF_ROUTE", "OVER_SPEED", "LOW_BATTERY", "POWER_CUT", "NO_SIGNAL", "ENGINE_ON", "MOVED",
            "ZONE_ENTERED", "ZONE_LEFT");
    private static final Set<String> ALLOWED_TRIP_STATUSES = Set.of(
            "PLANNED", "ACTIVE", "ARRIVED", "ENDED");

    private final FleetReadPort fleet;

    public FleetMcpToolsUseCase(FleetReadPort fleet) {
        this.fleet = fleet;
    }

    public List<VehicleSnapshot> listVehicles(String subject, Collection<String> tokenRoles, Integer limit) {
        requireAllowedTokenRole(subject, tokenRoles);
        int boundedLimit = normalizeLimit(limit);
        CallerContext caller = authorizeBusinessCaller(subject, tokenRoles);
        return fleet.listVehicles(caller, boundedLimit);
    }

    public VehicleSnapshot getVehicleStatus(String subject, Collection<String> tokenRoles, String plate) {
        requireAllowedTokenRole(subject, tokenRoles);
        String normalizedPlate = normalizePlate(plate);
        CallerContext caller = authorizeBusinessCaller(subject, tokenRoles);
        return fleet.findVehicleByPlate(caller, normalizedPlate)
                .orElseThrow(() -> new FleetToolException(Reason.VEHICLE_NOT_FOUND, "Vehicle not found"));
    }

    public List<AlertSnapshot> listAlerts(
            String subject, Collection<String> tokenRoles, Instant from, Instant to, String type, Integer limit) {
        requireAllowedTokenRole(subject, tokenRoles);
        validateWindow(from, to);
        String normalizedType = normalizeOptionalEnum(type, MAX_TYPE_LENGTH, ALLOWED_ALERT_TYPES, "alert type");
        int boundedLimit = normalizeLimit(limit);
        CallerContext caller = authorizeBusinessCaller(subject, tokenRoles);
        return fleet.listAlerts(caller, from, to, normalizedType, boundedLimit);
    }

    public List<TripSnapshot> listTrips(
            String subject, Collection<String> tokenRoles, Instant from, Instant to, String status, Integer limit) {
        requireAllowedTokenRole(subject, tokenRoles);
        validateWindow(from, to);
        String normalizedStatus = normalizeOptionalEnum(status, MAX_STATUS_LENGTH, ALLOWED_TRIP_STATUSES, "trip status");
        int boundedLimit = normalizeLimit(limit);
        CallerContext caller = authorizeBusinessCaller(subject, tokenRoles);
        return fleet.listTrips(caller, from, to, normalizedStatus, boundedLimit);
    }

    private static void requireAllowedTokenRole(String subject, Collection<String> tokenRoles) {
        if (subject == null || subject.isBlank() || tokenRoles == null) {
            throw new FleetToolException(Reason.UNAUTHORIZED_ROLE, "Caller role is not allowed");
        }
        boolean hasAllowedRole = tokenRoles.stream()
                .map(CallerRole::parse)
                .anyMatch(java.util.Optional::isPresent);
        if (!hasAllowedRole) {
            throw new FleetToolException(Reason.UNAUTHORIZED_ROLE, "Caller role is not allowed");
        }
    }

    /** The Business plan and an active account: the same rule for the tools, the questions and the search. */
    public CallerContext authorizeBusinessCaller(String subject, Collection<String> tokenRoles) {
        CallerContext caller = fleet.findCallerBySubject(subject)
                .orElseThrow(() -> new FleetToolException(Reason.ACCOUNT_NOT_FOUND, "User has no account"));
        if (!tokenRoles.contains(caller.role().name())) {
            throw new FleetToolException(Reason.UNAUTHORIZED_ROLE, "Token role does not match user profile");
        }
        if (!caller.isBusinessPlan()) {
            throw new FleetToolException(Reason.BUSINESS_PLAN_REQUIRED, "Business plan is required");
        }
        if (!caller.isOperational()) {
            throw new FleetToolException(Reason.ACCOUNT_NOT_ACTIVE, "Account is not active");
        }
        return caller;
    }

    private static int normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new FleetToolException(Reason.INVALID_INPUT, "limit must be between 1 and " + MAX_LIMIT);
        }
        return limit;
    }

    private static String normalizePlate(String plate) {
        if (plate == null || plate.isBlank()) {
            throw new FleetToolException(Reason.INVALID_INPUT, "plate is required");
        }
        String trimmed = plate.trim();
        if (trimmed.length() > MAX_PLATE_LENGTH) {
            throw new FleetToolException(Reason.INVALID_INPUT, "plate must be at most " + MAX_PLATE_LENGTH + " characters");
        }
        return trimmed;
    }

    private static void validateWindow(Instant from, Instant to) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new FleetToolException(Reason.INVALID_INPUT, "from must be before to");
        }
        if (Duration.between(from, to).compareTo(MAX_WINDOW) > 0) {
            throw new FleetToolException(Reason.INVALID_INPUT, "time window must be at most 90 days");
        }
    }

    private static String normalizeOptionalEnum(String raw, int maxLen, Set<String> allowed, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLen || !allowed.contains(trimmed)) {
            throw new FleetToolException(Reason.INVALID_INPUT, "invalid " + label);
        }
        return trimmed;
    }
}
