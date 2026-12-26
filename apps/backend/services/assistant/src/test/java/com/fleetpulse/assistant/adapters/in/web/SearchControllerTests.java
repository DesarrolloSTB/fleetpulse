package com.fleetpulse.assistant.adapters.in.web;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.assistant.application.port.out.EmbeddingUnavailableException;
import com.fleetpulse.assistant.application.usecase.FleetMcpToolsUseCase;
import com.fleetpulse.assistant.application.usecase.SearchKnowledgeUseCase;
import com.fleetpulse.assistant.domain.assistant.KnowledgeResult;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class SearchControllerTests {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SearchKnowledgeUseCase searchKnowledge;

    @MockitoBean
    private FleetMcpToolsUseCase fleet;

    @Test
    void returnsTheSourcesOfTheSignedInAccount() throws Exception {
        when(searchKnowledge.execute("admin-a", "phone", 5))
                .thenReturn(List.of(new KnowledgeResult("knowledge/phone-gps.md#phone-gps", "a".repeat(300), 0.9)));

        search("ROLE_ACCOUNT_ADMIN", "{\"query\":\"phone\",\"limit\":5}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].source").value("knowledge/phone-gps.md#phone-gps"))
                .andExpect(jsonPath("$.items[0].snippet").value("a".repeat(200)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"query\":\" \"}", "{\"query\":\"a\",\"limit\":0}", "{\"query\":\"a\",\"limit\":21}"})
    void rejectsAWrongRequest(String body) throws Exception {
        search("ROLE_ACCOUNT_ADMIN", body).andExpect(status().isBadRequest());
    }

    @Test
    void isOnlyForTheAccountAdmin() throws Exception {
        search("ROLE_DRIVER", "{\"query\":\"phone\"}").andExpect(status().isForbidden());
    }

    @Test
    void answersServiceUnavailableWhenTheModelFails() throws Exception {
        when(searchKnowledge.execute("admin-a", "phone", 5))
                .thenThrow(new EmbeddingUnavailableException(new IllegalStateException("timeout")));

        search("ROLE_ACCOUNT_ADMIN", "{\"query\":\"phone\",\"limit\":5}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ASSISTANT_UNAVAILABLE"));
    }

    private ResultActions search(String role, String body) throws Exception {
        return mvc.perform(post(SearchController.PATH)
                .with(jwt().jwt(token -> token.subject("admin-a")).authorities(new SimpleGrantedAuthority(role)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
