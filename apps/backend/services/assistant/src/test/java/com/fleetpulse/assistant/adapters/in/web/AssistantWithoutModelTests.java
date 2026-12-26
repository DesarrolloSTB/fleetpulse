package com.fleetpulse.assistant.adapters.in.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.assistant.application.usecase.FleetMcpToolsUseCase;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Default configuration (ASSISTANT_LLM_PROVIDER=none): the service starts and answers 503. */
@SpringBootTest
@AutoConfigureMockMvc
class AssistantWithoutModelTests {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FleetMcpToolsUseCase fleet;

    @Test
    void answersServiceUnavailableWithoutAModel() throws Exception {
        mvc.perform(post(AssistantController.PATH)
                        .with(jwt().authorities(List.of(new SimpleGrantedAuthority("ROLE_ACCOUNT_ADMIN"))))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"hi\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ASSISTANT_UNAVAILABLE"));
    }
}
