package com.fleetpulse.coreapi.adapters.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** FTW-56 criteria 5, 6 and 8: only the origin of the environment may call core-api. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cors-test",
        "fleetpulse.cors.allowed-origins=https://qa.fleetpulse.test,http://localhost:5173"})
@AutoConfigureMockMvc
class CorsTests {

    private static final String VEHICLES = "/api/v1/vehicles";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @Test
    void answersThePreflightOfAnAllowedOriginWithoutAToken() throws Exception {
        mvc.perform(options(VEHICLES)
                        .header("Origin", "https://qa.fleetpulse.test")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://qa.fleetpulse.test"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    /** API Gateway sends the preflight to core-api, and the web is now on another host (FTW-211). */
    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PUT", "DELETE"})
    void answersThePreflightOfEveryMethodOfTheApps(String method) throws Exception {
        mvc.perform(options(VEHICLES)
                        .header("Host", "api.fleetpulse.test")
                        .header("Origin", "https://qa.fleetpulse.test")
                        .header("Access-Control-Request-Method", method)
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://qa.fleetpulse.test"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString(method)))
                .andExpect(header().string("Access-Control-Allow-Headers", "authorization, content-type"));
    }

    /** Without the CORS headers the browser hides the 401, and the app cannot send the user to the login. */
    @Test
    void addsTheCorsHeaderToARequestWithoutAToken() throws Exception {
        mvc.perform(get(VEHICLES).header("Origin", "https://qa.fleetpulse.test"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://qa.fleetpulse.test"));
    }

    @Test
    void blocksThePreflightOfAnUnknownOrigin() throws Exception {
        mvc.perform(options(VEHICLES)
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void addsTheCorsHeaderToAnAuthenticatedRequestOfAnAllowedOrigin() throws Exception {
        mvc.perform(get("/api/v1/anything").header("Origin", "http://localhost:5173").with(jwt()))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void refusesAnOpenOrMissingOriginList() {
        assertThatThrownBy(() -> new CorsProperties(List.of())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new CorsProperties(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new CorsProperties(List.of("*"))).isInstanceOf(IllegalStateException.class);
        // What QA/PROD get when CORS_ALLOWED_ORIGINS is not set.
        assertThatThrownBy(() -> new CorsProperties(List.of("${CORS_ALLOWED_ORIGINS}")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsTheOriginsOfTheDesktopAndAndroidApp() {
        assertThat(new CorsProperties(List.of("tauri://localhost", "http://tauri.localhost", "http://localhost:1420"))
                .allowedOrigins()).hasSize(3);
    }

    @Test
    void trimsTheOriginsOfTheVariable() {
        assertThat(new CorsProperties(List.of(" https://qa.fleetpulse.test ", "")).allowedOrigins())
                .containsExactly("https://qa.fleetpulse.test");
    }
}
