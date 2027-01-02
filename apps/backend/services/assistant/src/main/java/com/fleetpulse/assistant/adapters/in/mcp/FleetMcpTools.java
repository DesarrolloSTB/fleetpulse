package com.fleetpulse.assistant.adapters.in.mcp;

import com.fleetpulse.assistant.application.usecase.FleetMcpToolsUseCase;
import com.fleetpulse.assistant.domain.mcp.FleetToolException;
import com.fleetpulse.assistant.domain.mcp.FleetToolException.Reason;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * FTW-119 part 2: thin MCP input adapter exposing the four read-only fleet tools over
 * {@code /assistant/mcp}. Caller identity and roles come strictly from Spring Security's
 * authenticated JWT context, never from tool arguments.
 */
@Component
public class FleetMcpTools {

    private static final Logger log = LoggerFactory.getLogger(FleetMcpTools.class);
    private static final String ROLE_PREFIX = "ROLE_";

    private final FleetMcpToolsUseCase useCase;
    private final JsonMapper jsonMapper;

    public FleetMcpTools(FleetMcpToolsUseCase useCase, JsonMapper jsonMapper) {
        this.useCase = useCase;
        this.jsonMapper = jsonMapper;
    }

    @McpTool(
            name = "list_vehicles",
            description = "List active vehicles visible to the authenticated Business caller.",
            annotations = @McpTool.McpAnnotations(
                    title = "List vehicles",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false))
    public CallToolResult listVehicles(
            @McpToolParam(description = "Maximum number of vehicles to return (1-100, default 50)", required = false)
            Integer limit) {
        return execute("list_vehicles", () -> {
            CallerIdentity caller = authenticatedCaller();
            return useCase.listVehicles(caller.subject(), caller.roles(), limit);
        });
    }

    @McpTool(
            name = "get_vehicle_status",
            description = "Get the operational snapshot of one visible active vehicle by license plate.",
            annotations = @McpTool.McpAnnotations(
                    title = "Get vehicle status",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false))
    public CallToolResult getVehicleStatus(
            @McpToolParam(description = "Vehicle license plate (max 20 characters)", required = true)
            String plate) {
        return execute("get_vehicle_status", () -> {
            CallerIdentity caller = authenticatedCaller();
            return useCase.getVehicleStatus(caller.subject(), caller.roles(), plate);
        });
    }

    @McpTool(
            name = "list_alerts",
            description = "List alerts for visible vehicles in a time window (max 90 days), newest first.",
            annotations = @McpTool.McpAnnotations(
                    title = "List alerts",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false))
    public CallToolResult listAlerts(
            @McpToolParam(description = "Start of window as an ISO-8601 instant (inclusive)", required = true)
            String from,
            @McpToolParam(description = "End of window as an ISO-8601 instant (exclusive)", required = true)
            String to,
            @McpToolParam(
                    description = "Optional alert type (SOS, OFF_ROUTE, OVER_SPEED, LOW_BATTERY, POWER_CUT, NO_SIGNAL, ENGINE_ON, MOVED, ZONE_ENTERED, ZONE_LEFT)",
                    required = false)
            String type,
            @McpToolParam(description = "Maximum number of alerts to return (1-100, default 50)", required = false)
            Integer limit) {
        return execute("list_alerts", () -> {
            CallerIdentity caller = authenticatedCaller();
            Instant fromInstant = parseInstant(from, "from");
            Instant toInstant = parseInstant(to, "to");
            return useCase.listAlerts(caller.subject(), caller.roles(), fromInstant, toInstant, type, limit);
        });
    }

    @McpTool(
            name = "list_trips",
            description = "List trips for visible vehicles in a time window (max 90 days), newest first.",
            annotations = @McpTool.McpAnnotations(
                    title = "List trips",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false))
    public CallToolResult listTrips(
            @McpToolParam(description = "Start of window as an ISO-8601 instant (inclusive)", required = true)
            String from,
            @McpToolParam(description = "End of window as an ISO-8601 instant (exclusive)", required = true)
            String to,
            @McpToolParam(description = "Optional trip status (PLANNED, ACTIVE, ARRIVED, ENDED)", required = false)
            String status,
            @McpToolParam(description = "Maximum number of trips to return (1-100, default 50)", required = false)
            Integer limit) {
        return execute("list_trips", () -> {
            CallerIdentity caller = authenticatedCaller();
            Instant fromInstant = parseInstant(from, "from");
            Instant toInstant = parseInstant(to, "to");
            return useCase.listTrips(caller.subject(), caller.roles(), fromInstant, toInstant, status, limit);
        });
    }

    private CallToolResult execute(String toolName, Supplier<Object> action) {
        try {
            String json = jsonMapper.writeValueAsString(action.get());
            return CallToolResult.builder()
                    .addTextContent(json)
                    .isError(false)
                    .build();
        } catch (FleetToolException ex) {
            log.warn("MCP tool denied or rejected: tool={} reason={}", toolName, ex.reason());
            return errorResult(ex.reason().name(), ex.getMessage());
        } catch (Exception ex) {
            // Never log exception messages, SQL, plates, arguments, or tokens.
            log.error("MCP tool failed unexpectedly: tool={} reason=INTERNAL_ERROR type={}",
                    toolName, ex.getClass().getSimpleName());
            return errorResult("INTERNAL_ERROR", "Unable to execute tool");
        }
    }

    private static CallToolResult errorResult(String reason, String safeMessage) {
        return CallToolResult.builder()
                .addTextContent(reason + ": " + safeMessage)
                .isError(true)
                .build();
    }

    private static CallerIdentity authenticatedCaller() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new FleetToolException(Reason.UNAUTHORIZED_ROLE, "Caller role is not allowed");
        }
        String subject = auth.getName();
        if (subject == null || subject.isBlank()) {
            throw new FleetToolException(Reason.UNAUTHORIZED_ROLE, "Caller role is not allowed");
        }
        List<String> roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority != null && !authority.isBlank())
                .map(authority -> authority.startsWith(ROLE_PREFIX)
                        ? authority.substring(ROLE_PREFIX.length())
                        : authority)
                .toList();
        return new CallerIdentity(subject, roles);
    }

    private static Instant parseInstant(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new FleetToolException(Reason.INVALID_INPUT, field + " is required");
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException ignored) {
            throw new FleetToolException(Reason.INVALID_INPUT, field + " must be a valid ISO-8601 instant");
        }
    }

    private record CallerIdentity(String subject, List<String> roles) {
    }
}
