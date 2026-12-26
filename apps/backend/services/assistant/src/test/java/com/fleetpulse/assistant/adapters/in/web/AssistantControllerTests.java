package com.fleetpulse.assistant.adapters.in.web;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.assistant.application.port.out.FleetReadPort;
import com.fleetpulse.assistant.application.usecase.AskAssistantUseCase;
import com.fleetpulse.assistant.domain.assistant.AssistantAnswer;
import com.fleetpulse.assistant.domain.assistant.AnswerSource;
import com.fleetpulse.assistant.domain.mcp.CallerContext;
import com.fleetpulse.assistant.domain.mcp.CallerRole;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * FTW-78: web adapter tests with a mocked {@link JwtDecoder} (the Keycloak JWKS is not needed).
 * Default configuration ({@code assistant.llm.provider=none}), so no API key is required.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AssistantControllerTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @MockitoBean
    private AskAssistantUseCase askAssistant;

    @MockitoBean
    private FleetReadPort fleet;

    @BeforeEach
    void businessAccount() {
        when(fleet.findCallerBySubject("admin-a")).thenReturn(caller("BUSINESS", "ACTIVE"));
    }

    @Test
    void askReturnsAnswerAndConversationIdForAccountAdmin() throws Exception {
        when(decoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        when(askAssistant.execute(eq("admin-a"), eq("Is DEMO-001 online?"), isNull()))
                .thenReturn(new AssistantAnswer(
                        "Yes, DEMO-001 is online", "conv-1", List.of(new AnswerSource("knowledge/map.md#status", "Vehicle status"))));

        mvc.perform(post(AssistantController.PATH)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Is DEMO-001 online?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Yes, DEMO-001 is online"))
                .andExpect(jsonPath("$.conversationId").value("conv-1"))
                .andExpect(jsonPath("$.sources[0].source").value("knowledge/map.md#status"))
                .andExpect(jsonPath("$.sources[0].snippet").value("Vehicle status"));

        // The account/user id comes from the token subject, never from the body.
        verify(askAssistant).execute("admin-a", "Is DEMO-001 online?", null);
    }

    @Test
    void passesTheConversationIdThrough() throws Exception {
        when(decoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        when(askAssistant.execute("admin-a", "And DEMO-002?", "conv-1"))
                .thenReturn(new AssistantAnswer("DEMO-002 is offline", "conv-1", List.of()));

        mvc.perform(post(AssistantController.PATH)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"And DEMO-002?\",\"conversationId\":\"conv-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("conv-1"));
    }

    @Test
    void rejectsMissingAndInvalidTokensWithErrorSchema() throws Exception {
        mvc.perform(post(AssistantController.PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"hi\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        when(decoder.decode("bad-token")).thenThrow(new BadJwtException("bad token"));
        mvc.perform(post(AssistantController.PATH)
                        .header("Authorization", "Bearer bad-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"hi\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(askAssistant);
    }

    @Test
    void searchRejectsUnauthenticatedRequestsAndNeedsEmbeddings() throws Exception {
        mvc.perform(post(SearchController.PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"vehicle status\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        when(decoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        mvc.perform(post(SearchController.PATH)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"vehicle status\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ASSISTANT_UNAVAILABLE"));
    }

    @Test
    void rejectsRolesWithoutAccessWithErrorSchema() throws Exception {
        when(decoder.decode("driver-token")).thenReturn(jwt("driver-1", "DRIVER"));

        mvc.perform(post(AssistantController.PATH)
                        .header("Authorization", "Bearer driver-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"hi\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(askAssistant);
    }

    @Test
    void askAndSearchNeedTheBusinessPlanAndAnActiveAccount() throws Exception {
        when(decoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));
        for (var account : Map.of(
                "PERSONAL ACTIVE", "BUSINESS_PLAN_REQUIRED",
                "FLEET ACTIVE", "BUSINESS_PLAN_REQUIRED",
                "BUSINESS READ_ONLY", "ACCOUNT_NOT_ACTIVE").entrySet()) {
            String[] planAndStatus = account.getKey().split(" ");
            when(fleet.findCallerBySubject("admin-a")).thenReturn(caller(planAndStatus[0], planAndStatus[1]));
            for (var request : Map.of(
                    AssistantController.PATH, "{\"question\":\"hi\"}",
                    SearchController.PATH, "{\"query\":\"hi\"}").entrySet()) {
                mvc.perform(post(request.getKey())
                                .header("Authorization", "Bearer admin-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request.getValue()))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value(account.getValue()));
            }
        }
        verifyNoInteractions(askAssistant);
    }

    @Test
    void rejectsBlankOrTooLongQuestionWithErrorSchema() throws Exception {
        when(decoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));

        mvc.perform(post(AssistantController.PATH)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mvc.perform(post(AssistantController.PATH)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        verifyNoInteractions(askAssistant);
    }

    @Test
    void rejectsMalformedJsonWithErrorSchema() throws Exception {
        when(decoder.decode("admin-token")).thenReturn(jwt("admin-a", "ACCOUNT_ADMIN"));

        mvc.perform(post(AssistantController.PATH)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        verifyNoInteractions(askAssistant);
    }

    private static Optional<CallerContext> caller(String plan, String status) {
        return Optional.of(new CallerContext(
                UUID.randomUUID(), UUID.randomUUID(), CallerRole.ACCOUNT_ADMIN, plan, status));
    }

    private static Jwt jwt(String subject, String role) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }
}
