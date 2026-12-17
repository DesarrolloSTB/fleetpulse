package com.fleetpulse.websecurity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import tools.jackson.databind.json.JsonMapper;

/** The 401 and 403 answers keep the bearer header and use the JSON error format of the contract. */
class JsonSecurityErrorsTests {

    private final ApiErrorWriter errors = new ApiErrorWriter(JsonMapper.builder().build());

    @Test
    void missingTokenAnswers401WithJsonBody() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new JsonAuthenticationEntryPoint(errors)
                .commence(new MockHttpServletRequest(), response, new BadCredentialsException("no token"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer");
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString())
                .isEqualTo("{\"code\":\"UNAUTHORIZED\",\"message\":\"A valid bearer token is required\"}");
    }

    @Test
    void wrongRoleAnswers403WithJsonBody() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new JsonAccessDeniedHandler(errors)
                .handle(new MockHttpServletRequest(), response, new AccessDeniedException("denied"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getHeader(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer");
        assertThat(response.getContentAsString())
                .isEqualTo("{\"code\":\"FORBIDDEN\",\"message\":\"Your role does not allow this action\"}");
    }
}
