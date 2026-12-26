package com.fleetpulse.assistant.adapters.in.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fleetpulse.assistant.application.port.out.FleetReadPort;
import com.fleetpulse.assistant.domain.mcp.AlertSnapshot;
import com.fleetpulse.assistant.domain.mcp.CallerContext;
import com.fleetpulse.assistant.domain.mcp.CallerRole;
import com.fleetpulse.assistant.domain.mcp.TripRouteSummary;
import com.fleetpulse.assistant.domain.mcp.TripSnapshot;
import com.fleetpulse.assistant.domain.mcp.VehicleSnapshot;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * FTW-119 part 2: end-to-end HTTP tests against the stateless Streamable HTTP MCP endpoint
 * ({@code /assistant/mcp}) running on a real servlet container thread.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FleetMcpEndpointTests {

    private static final Instant T0 = Instant.parse("2026-12-20T00:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-21T00:00:00Z");
    private static final UUID ACCOUNT_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID PROFILE_A = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID VEHICLE_1 = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @LocalServerPort
    private int port;

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private FleetReadPort fleetReadPort;

    private final HttpClient http = HttpClient.newHttpClient();
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void attachLogAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger(FleetMcpTools.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        logger.addAppender(logAppender);
    }

    @AfterEach
    void detachLogAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger(FleetMcpTools.class);
        logger.detachAppender(logAppender);
    }

    @Test
    void rejectsMissingAndInvalidTokensWith401() throws Exception {
        HttpResponse<String> noToken = postMcpRaw(null, null, initializeBody());
        assertThat(noToken.statusCode()).isEqualTo(401);
        assertThat(jsonMapper.readTree(noToken.body()).get("code").asString()).isEqualTo("UNAUTHORIZED");

        when(jwtDecoder.decode("bad-token")).thenThrow(new BadJwtException("invalid"));
        HttpResponse<String> badToken = postMcpRaw("bad-token", null, initializeBody());
        assertThat(badToken.statusCode()).isEqualTo(401);
        assertThat(jsonMapper.readTree(badToken.body()).get("code").asString()).isEqualTo("UNAUTHORIZED");

        verifyNoInteractions(fleetReadPort);
    }

    @Test
    void exposesOnlyStatelessPostAssistantMcpAndNoSseEndpoints() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));

        assertThat(get("/assistant/mcp", "admin-token").statusCode()).isEqualTo(405);
        assertThat(get("/sse", "admin-token").statusCode()).isEqualTo(404);
        assertThat(postRaw("/sse", "admin-token", null, "{}").statusCode()).isEqualTo(404);
        assertThat(postRaw("/mcp/message", "admin-token", null, "{}").statusCode()).isEqualTo(404);
        assertThat(postRaw("/mcp", "admin-token", null, initializeBody()).statusCode()).isEqualTo(404);
    }

    @Test
    void enforcesOriginValidationAgainstAllowedCorsOrigins() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));

        HttpResponse<String> untrusted = postMcpRaw("admin-token", "https://evil.example", initializeBody());
        assertThat(untrusted.statusCode()).isEqualTo(403);

        HttpResponse<String> allowed = postMcpRaw("admin-token", "http://localhost:5173", initializeBody());
        assertThat(allowed.statusCode()).isEqualTo(200);
    }

    @Test
    void initializeIsStatelessAndToolsListExposesFourReadOnlyToolsWithoutIdentityParams() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));

        HttpResponse<String> initResp = postMcpRaw("admin-token", null, initializeBody());
        assertThat(initResp.statusCode()).isEqualTo(200);
        assertThat(initResp.headers().firstValue("Mcp-Session-Id")).isEmpty();

        JsonNode initJson = jsonMapper.readTree(initResp.body());
        assertThat(initJson.at("/result/serverInfo/name").asString()).isEqualTo("fleetpulse-assistant");
        assertThat(initJson.at("/result/capabilities/tools").isObject()).isTrue();
        assertThat(initJson.at("/result/capabilities/resources").isMissingNode()).isTrue();
        assertThat(initJson.at("/result/capabilities/prompts").isMissingNode()).isTrue();

        // Independent stateless call (no Mcp-Session-Id header)
        JsonNode listJson = postMcpJson("admin-token", "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");
        JsonNode tools = listJson.at("/result/tools");
        assertThat(tools.isArray()).isTrue();
        assertThat(tools).hasSize(4);

        List<String> names = new java.util.ArrayList<>();
        for (JsonNode tool : tools) {
            String name = tool.get("name").asString();
            names.add(name);
            assertThat(tool.at("/annotations/readOnlyHint").asBoolean()).isTrue();
            assertThat(tool.at("/annotations/destructiveHint").asBoolean()).isFalse();

            JsonNode props = tool.at("/inputSchema/properties");
            for (String propName : props.propertyNames()) {
                String lower = propName.toLowerCase();
                assertThat(lower)
                        .doesNotContain("account")
                        .doesNotContain("plan")
                        .doesNotContain("role")
                        .doesNotContain("user");
            }
        }
        assertThat(names).containsExactlyInAnyOrder(
                "list_vehicles", "get_vehicle_status", "list_alerts", "list_trips");
    }

    @Test
    void toolsCallWorksForBusinessAdminAndPropagatesJwtSubjectToToolThread() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        CallerContext callerA = new CallerContext(ACCOUNT_A, PROFILE_A, CallerRole.ACCOUNT_ADMIN, "BUSINESS", "ACTIVE");
        VehicleSnapshot truck = new VehicleSnapshot(
                VEHICLE_1, "PBA-101", "TRUCK", "Hino", "OFF", "LOCKED", false, 90, "GT06", "INSTALLED");
        AlertSnapshot alert = new AlertSnapshot(
                UUID.randomUUID(), VEHICLE_1, "PBA-101", "OVER_SPEED", "98", T0, null);
        TripSnapshot trip = new TripSnapshot(
                UUID.randomUUID(), VEHICLE_1, "PBA-101", "ACTIVE", T0, T0, null, null,
                List.of(new TripRouteSummary("Client A", "ACTIVE", null, false)));

        when(fleetReadPort.findCallerBySubject("admin-a")).thenReturn(Optional.of(callerA));
        when(fleetReadPort.listVehicles(callerA, 50)).thenReturn(List.of(truck));
        when(fleetReadPort.findVehicleByPlate(callerA, "PBA-101")).thenReturn(Optional.of(truck));
        when(fleetReadPort.listAlerts(callerA, T0, T1, "OVER_SPEED", 25)).thenReturn(List.of(alert));
        when(fleetReadPort.listTrips(callerA, T0, T1, "ACTIVE", 10)).thenReturn(List.of(trip));

        JsonNode vehiclesRes = callTool("admin-token", "list_vehicles", Map.of());
        assertThat(vehiclesRes.at("/result/isError").asBoolean()).isFalse();
        assertThat(vehiclesRes.at("/result/content/0/text").asString()).contains("PBA-101");

        JsonNode statusRes = callTool("admin-token", "get_vehicle_status", Map.of("plate", "PBA-101"));
        assertThat(statusRes.at("/result/isError").asBoolean()).isFalse();
        assertThat(statusRes.at("/result/content/0/text").asString()).contains("Hino");

        JsonNode alertsRes = callTool("admin-token", "list_alerts", Map.of(
                "from", T0.toString(), "to", T1.toString(), "type", "OVER_SPEED", "limit", 25));
        assertThat(alertsRes.at("/result/isError").asBoolean()).isFalse();
        assertThat(alertsRes.at("/result/content/0/text").asString()).contains("OVER_SPEED");

        JsonNode tripsRes = callTool("admin-token", "list_trips", Map.of(
                "from", T0.toString(), "to", T1.toString(), "status", "ACTIVE", "limit", 10));
        assertThat(tripsRes.at("/result/isError").asBoolean()).isFalse();
        assertThat(tripsRes.at("/result/content/0/text").asString()).contains("Client A");

        verify(fleetReadPort, org.mockito.Mockito.times(4)).findCallerBySubject("admin-a");
    }

    @Test
    void listAlertsAcceptsMovedAlertType() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        CallerContext callerA = new CallerContext(ACCOUNT_A, PROFILE_A, CallerRole.ACCOUNT_ADMIN, "BUSINESS", "ACTIVE");
        AlertSnapshot moved = new AlertSnapshot(
                UUID.randomUUID(), VEHICLE_1, "PBA-101", "MOVED", null, T0, null);
        when(fleetReadPort.findCallerBySubject("admin-a")).thenReturn(Optional.of(callerA));
        when(fleetReadPort.listAlerts(callerA, T0, T1, "MOVED", 50)).thenReturn(List.of(moved));

        JsonNode res = callTool("admin-token", "list_alerts", Map.of(
                "from", T0.toString(), "to", T1.toString(), "type", "MOVED"));
        assertThat(res.at("/result/isError").asBoolean()).isFalse();
        assertThat(res.at("/result/content/0/text").asString()).contains("MOVED");
        verify(fleetReadPort).listAlerts(callerA, T0, T1, "MOVED", 50);
    }

    @Test
    void returnsVehicleNotFoundForOtherAccountsPlateAndLogsOnlyToolAndReason() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        CallerContext callerA = new CallerContext(ACCOUNT_A, PROFILE_A, CallerRole.ACCOUNT_ADMIN, "BUSINESS", "ACTIVE");
        when(fleetReadPort.findCallerBySubject("admin-a")).thenReturn(Optional.of(callerA));
        when(fleetReadPort.findVehicleByPlate(callerA, "BBB-999")).thenReturn(Optional.empty());

        JsonNode res = callTool("admin-token", "get_vehicle_status", Map.of("plate", "BBB-999"));
        assertThat(res.at("/result/isError").asBoolean()).isTrue();
        assertThat(res.at("/result/content/0/text").asString()).isEqualTo("VEHICLE_NOT_FOUND: Vehicle not found");

        assertLogsContainOnlyToolAndReason("get_vehicle_status", "VEHICLE_NOT_FOUND", "BBB-999", "admin-token");
    }

    @Test
    void refusesFleetPlanReadOnlyAccountAndWrongRole() throws Exception {
        when(jwtDecoder.decode("fleet-token")).thenReturn(jwt("admin-fleet", "ACCOUNT_ADMIN"));
        when(fleetReadPort.findCallerBySubject("admin-fleet"))
                .thenReturn(Optional.of(new CallerContext(ACCOUNT_A, PROFILE_A, CallerRole.ACCOUNT_ADMIN, "FLEET", "ACTIVE")));

        JsonNode fleetRes = callTool("fleet-token", "list_vehicles", Map.of());
        assertThat(fleetRes.at("/result/isError").asBoolean()).isTrue();
        assertThat(fleetRes.at("/result/content/0/text").asString()).contains("BUSINESS_PLAN_REQUIRED");

        when(jwtDecoder.decode("ro-token")).thenReturn(jwt("admin-ro", "ACCOUNT_ADMIN"));
        when(fleetReadPort.findCallerBySubject("admin-ro"))
                .thenReturn(Optional.of(new CallerContext(ACCOUNT_A, PROFILE_A, CallerRole.ACCOUNT_ADMIN, "BUSINESS", "READ_ONLY")));

        JsonNode roRes = callTool("ro-token", "list_vehicles", Map.of());
        assertThat(roRes.at("/result/isError").asBoolean()).isTrue();
        assertThat(roRes.at("/result/content/0/text").asString()).contains("ACCOUNT_NOT_ACTIVE");

        when(jwtDecoder.decode("scheduler-token")).thenReturn(jwt("sched-1", "SCHEDULER"));
        JsonNode schedRes = callTool("scheduler-token", "list_vehicles", Map.of());
        assertThat(schedRes.at("/result/isError").asBoolean()).isTrue();
        assertThat(schedRes.at("/result/content/0/text").asString()).contains("UNAUTHORIZED_ROLE");

        verify(fleetReadPort, org.mockito.Mockito.never()).listVehicles(any(), anyInt());
    }

    @Test
    void refusesBadInputWithoutQueryingDatabase() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));

        JsonNode blankPlate = callTool("admin-token", "get_vehicle_status", Map.of("plate", "   "));
        assertThat(blankPlate.at("/result/isError").asBoolean()).isTrue();
        assertThat(blankPlate.at("/result/content/0/text").asString()).contains("INVALID_INPUT");

        JsonNode badLimit = callTool("admin-token", "list_vehicles", Map.of("limit", 101));
        assertThat(badLimit.at("/result/isError").asBoolean()).isTrue();
        assertThat(badLimit.at("/result/content/0/text").asString()).contains("INVALID_INPUT");

        JsonNode badDate = callTool("admin-token", "list_alerts", Map.of("from", "not-a-date", "to", T1.toString()));
        assertThat(badDate.at("/result/isError").asBoolean()).isTrue();
        assertThat(badDate.at("/result/content/0/text").asString()).contains("INVALID_INPUT");

        JsonNode badStatus = callTool("admin-token", "list_trips", Map.of(
                "from", T0.toString(), "to", T1.toString(), "status", "UNKNOWN"));
        assertThat(badStatus.at("/result/isError").asBoolean()).isTrue();
        assertThat(badStatus.at("/result/content/0/text").asString()).contains("INVALID_INPUT");

        verifyNoInteractions(fleetReadPort);
    }

    @Test
    void refusesAnArgumentOfTheWrongTypeWithoutInternalNames() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));

        String response = callTool("admin-token", "list_vehicles", Map.of("limit", "abc")).toString();

        assertThat(response).containsAnyOf("\"isError\":true", "\"error\":")
                .doesNotContain("Exception", "com.fleetpulse", "java.lang", "org.springframework");
        verifyNoInteractions(fleetReadPort);
    }

    @Test
    void sanitizesUnexpectedExceptionsAndLogsNoSecretsOrSql() throws Exception {
        when(jwtDecoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        CallerContext callerA = new CallerContext(ACCOUNT_A, PROFILE_A, CallerRole.ACCOUNT_ADMIN, "BUSINESS", "ACTIVE");
        when(fleetReadPort.findCallerBySubject("admin-a")).thenReturn(Optional.of(callerA));
        when(fleetReadPort.listVehicles(eq(callerA), anyInt()))
                .thenThrow(new RuntimeException(
                        "ERROR: SELECT * FROM vehicle WHERE plate = 'SECRET-999'",
                        new IllegalStateException("jdbc:postgresql://internal-db:5432/fleet")));

        JsonNode res = callTool("admin-token", "list_vehicles", Map.of("limit", 5));
        assertThat(res.at("/result/isError").asBoolean()).isTrue();
        String text = res.at("/result/content/0/text").asString();
        assertThat(text).isEqualTo("INTERNAL_ERROR: Unable to execute tool");
        assertThat(text)
                .doesNotContain("SELECT")
                .doesNotContain("SECRET-999")
                .doesNotContain("postgresql")
                .doesNotContain("RuntimeException")
                .doesNotContain("IllegalStateException");

        assertLogsContainOnlyToolAndReason("list_vehicles", "INTERNAL_ERROR", "SECRET-999", "SELECT", "postgresql");
    }

    private void assertLogsContainOnlyToolAndReason(String tool, String reason, String... forbiddenFragments) {
        List<String> messages = logAppender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
        assertThat(messages).anySatisfy(msg -> assertThat(msg).contains(tool).contains(reason));
        for (String msg : messages) {
            for (String forbidden : forbiddenFragments) {
                assertThat(msg).doesNotContain(forbidden);
            }
        }
    }

    private JsonNode callTool(String token, String name, Map<String, Object> arguments) throws Exception {
        Map<String, Object> payload = Map.of(
                "jsonrpc", "2.0",
                "id", 10,
                "method", "tools/call",
                "params", Map.of("name", name, "arguments", arguments));
        return postMcpJson(token, jsonMapper.writeValueAsString(payload));
    }

    private JsonNode postMcpJson(String token, String body) throws Exception {
        HttpResponse<String> response = postMcpRaw(token, null, body);
        assertThat(response.statusCode()).isEqualTo(200);
        return jsonMapper.readTree(response.body());
    }

    private HttpResponse<String> postMcpRaw(String token, String origin, String body) throws Exception {
        return postRaw("/assistant/mcp", token, origin, body);
    }

    private HttpResponse<String> postRaw(String path, String token, String origin, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (origin != null) {
            builder.header("Origin", origin);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .GET();
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String initializeBody() {
        return """
                {
                  "jsonrpc": "2.0",
                  "id": 1,
                  "method": "initialize",
                  "params": {
                    "protocolVersion": "2025-03-26",
                    "capabilities": {},
                    "clientInfo": { "name": "test-client", "version": "1.0.0" }
                  }
                }
                """;
    }

    private static Jwt jwt(String subject, String role) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }
}
