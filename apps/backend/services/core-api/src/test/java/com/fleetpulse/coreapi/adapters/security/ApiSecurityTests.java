package com.fleetpulse.coreapi.adapters.security;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** FTW-56 criteria 1 to 4: the global chain of core-api with real Spring Security filters. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:api-security-test")
@AutoConfigureMockMvc
class ApiSecurityTests {

    private static final String ME = "/api/v1/test/me";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @Test
    void rejectsARequestWithoutTokenWithTheErrorFormat() throws Exception {
        mvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", org.hamcrest.Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void rejectsATokenTheDecoderDoesNotAccept() throws Exception {
        when(decoder.decode("forged")).thenThrow(new BadJwtException("Signed JWT rejected"));

        mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer forged"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void protectsEveryApiRouteNotOnlyTheVehicleList() throws Exception {
        mvc.perform(get("/api/v1/audit-events")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/audit-events").with(jwt())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/anything-new")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
    }

    @Test
    void leavesTheSamePublicPathsAsTheGatewayWithoutToken() throws Exception {
        // No controller yet (later tasks), so the answer is 404, never 401. The customer
        // tracking link has its controller since FTW-73: PublicTrackTests calls it without a token.
        mvc.perform(get("/api/osmand")).andExpect(status().isNotFound());
        mvc.perform(get("/api/positions")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/plans")).andExpect(status().isOk());
    }

    @Test
    void acceptsAValidToken() throws Exception {
        mvc.perform(get(ME).with(jwt().jwt(token -> token.subject("user-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("user-1"));
    }

    @Test
    void mapsTheKeycloakRealmRolesOfARealTokenToAuthorities() throws Exception {
        when(decoder.decode("keycloak-token")).thenReturn(Jwt.withTokenValue("keycloak-token")
                .header("alg", "RS256")
                .subject("2b9c0f9e-0000-4000-8000-000000000001")
                .claim("realm_access", Map.of("roles", List.of("ACCOUNT_ADMIN", "offline_access",
                        "default-roles-fleetpulse")))
                .build());

        mvc.perform(get(ME).header("Authorization", "Bearer keycloak-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("2b9c0f9e-0000-4000-8000-000000000001"))
                .andExpect(jsonPath("$.authorities").value(org.hamcrest.Matchers.contains("ROLE_ACCOUNT_ADMIN")));
    }

    /** Test-only endpoint that echoes who the chain authenticated and its roles. */
    @TestConfiguration
    static class EchoEndpoint {

        @RestController
        static class MeController {

            @GetMapping(ME)
            Map<String, Object> me(Authentication authentication) {
                return Map.of("name", authentication.getName(),
                        "authorities", authentication.getAuthorities().stream()
                                .map(GrantedAuthority::getAuthority)
                                // Spring Security 7 also adds factor authorities such as FACTOR_BEARER.
                                .filter(authority -> authority.startsWith("ROLE_"))
                                .sorted().toList());
            }
        }
    }
}
