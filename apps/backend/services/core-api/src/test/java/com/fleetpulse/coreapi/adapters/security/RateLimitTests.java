package com.fleetpulse.coreapi.adapters.security;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The limits of FTW-318 inside the real security chain; RateLimitFilterTests has the rules of the counter. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:rate-limit-test",
        "fleetpulse.cors.allowed-origins=http://localhost:5173",
        "fleetpulse.ratelimit.enabled=true"})
@AutoConfigureMockMvc
class RateLimitTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @MockitoBean
    private StringRedisTemplate redis;

    /** A write looks for the account, and this database has no tables. */
    @MockitoBean
    private CheckWriteAccessUseCase writeAccess;

    private final ValueOperations<String, String> values = mock();
    private final Map<String, Long> counters = new ConcurrentHashMap<>();

    @BeforeEach
    void countInMemory() {
        when(writeAccess.canWrite(anyString())).thenReturn(true);
        when(redis.opsForValue()).thenReturn(values);
        when(values.increment(anyString())).thenAnswer(call ->
                counters.merge(call.<String>getArgument(0).replaceAll(":\\d+$", ""), 1L, Long::sum));
    }

    @Test
    void theSixthSignUpOfOneAddressAnswers429() throws Exception {
        for (int i = 0; i < 5; i++) {
            signUp("9.9.9.9", 400);
        }
        signUp("9.9.9.9", 429);
        signUp("8.8.8.8", 400);
    }

    private void signUp(String client, int expected) throws Exception {
        mvc.perform(post("/api/v1/signup").contentType("application/json").content("{}")
                        .header("X-Forwarded-For", client))
                .andExpect(status().is(expected));
    }

    @Test
    void countsOncePerRequestOfAUserAndTheBrowserCanReadThe429() throws Exception {
        mvc.perform(get("/api/v1/plans").with(jwt().jwt(token -> token.subject("ana")))).andExpect(status().isOk());
        verify(values, times(1)).increment(startsWith("ratelimit:service:api:user:ana:"));

        counters.put("ratelimit:service:api:user:ana", 120L);
        mvc.perform(get("/api/v1/plans").header("Origin", "http://localhost:5173")
                        .with(jwt().jwt(token -> token.subject("ana"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    void aRequestWithoutTokenDoesNotUseTheQuota() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        verify(values, never()).increment(anyString());
    }
}
