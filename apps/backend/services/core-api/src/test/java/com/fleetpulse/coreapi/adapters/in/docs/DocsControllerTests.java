package com.fleetpulse.coreapi.adapters.in.docs;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The Swagger page and the contract are public, and nothing else is (FTW-319). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:docs-test")
@AutoConfigureMockMvc
class DocsControllerTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @Test
    void redirectsToThePage() throws Exception {
        mvc.perform(get("/api/docs")).andExpect(status().isPermanentRedirect())
                .andExpect(redirectedUrl("/api/docs/index.html"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "index.html", "init.js", "swagger-ui-bundle.js", "swagger-ui.css", "openapi.yaml", "components.yaml",
        "paths/account.yaml", "paths/assistant.yaml", "paths/devices.yaml", "paths/public.yaml",
        "paths/trips.yaml", "paths/vehicles.yaml"
    })
    void servesTheFilesWithoutToken(String file) throws Exception {
        mvc.perform(get("/api/docs/" + file)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    void showsTheCurrentContract() throws Exception {
        mvc.perform(get("/api/docs/openapi.yaml")).andExpect(content().string(containsString("title: FleetPulse API")));
    }

    @Test
    void doesNotOpenAnythingElse() throws Exception {
        mvc.perform(get("/api/docs/paths/missing.yaml")).andExpect(status().isNotFound());
        mvc.perform(get("/api/docs/application.yml")).andExpect(status().isNotFound());
        mvc.perform(post("/api/docs/init.js")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
    }
}
