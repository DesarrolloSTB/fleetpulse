package com.fleetpulse.websecurity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fleetpulse.websecurity.RateLimitFilter.Client;
import com.fleetpulse.websecurity.RateLimitFilter.Rule;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class RateLimitFilterTests {

    private static final String SIGNUP = "/api/v1/signup";
    private static final List<Rule> RULES = List.of(
            new Rule("signup", SIGNUP, 1, Client.IP),
            new Rule("tracker", "/api/v1/tracker/{imei}/**", 1, Client.DEVICE),
            new Rule("osmand", "/api/osmand/**", 1, Client.DEVICE),
            new Rule("api", "/api/**", 1, Client.USER));

    private final StringRedisTemplate redis = mock();
    private final ValueOperations<String, String> values = mock();
    private final Map<String, Long> counters = new HashMap<>();
    private Instant now = Instant.parse("2026-12-28T12:00:45Z");

    @BeforeEach
    void countInMemory() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.increment(anyString())).thenAnswer(call -> counters.merge(call.getArgument(0), 1L, Long::sum));
    }

    @Test
    void refusesWithTheErrorFormatUntilTheNextMinute() throws Exception {
        assertThat(call(from(SIGNUP, "9.9.9.9")).getStatus()).isEqualTo(200);

        MockHttpServletResponse refused = call(from(SIGNUP, "9.9.9.9"));
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("15");
        assertThat(refused.getContentAsString()).contains("\"code\":\"RATE_LIMITED\"");
        assertThat(call(from(SIGNUP, "8.8.8.8")).getStatus()).isEqualTo(200);

        now = now.plusSeconds(15);
        assertThat(call(from(SIGNUP, "9.9.9.9")).getStatus()).isEqualTo(200);
    }

    @Test
    void aForgedAddressDoesNotGiveANewQuota() throws Exception {
        call(from(SIGNUP, "9.9.9.9"));
        assertThat(call(from(SIGNUP, "1.1.1.1, 9.9.9.9")).getStatus()).isEqualTo(429);

        MockHttpServletRequest twoHeaders = from(SIGNUP, "2.2.2.2");
        twoHeaders.addHeader("X-Forwarded-For", "9.9.9.9, 10.0.0.1, 10.0.0.2");
        assertThat(call(twoHeaders).getStatus()).isEqualTo(429);
    }

    @Test
    void twoDevicesBehindOneAddressDoNotShareTheQuota() throws Exception {
        assertThat(call(from("/api/v1/tracker/111/positions", "9.9.9.9")).getStatus()).isEqualTo(200);
        assertThat(call(from("/api/v1/tracker/222/positions", "9.9.9.9")).getStatus()).isEqualTo(200);
        assertThat(call(from("/api/v1/tracker/111/stop", "9.9.9.9")).getStatus()).isEqualTo(429);
        // The same IMEI in another spelling.
        assertThat(call(from("/api/v1/tracker/%3111;a=b/positions", "9.9.9.9")).getStatus()).isEqualTo(429);

        MockHttpServletRequest osmand = from("/api/osmand", "9.9.9.9");
        osmand.setParameter("id", "111");
        assertThat(call(osmand).getStatus()).isEqualTo(200);
        assertThat(call(from("/api/osmand", "9.9.9.9")).getStatus()).isEqualTo(200);
        assertThat(call(osmand).getStatus()).isEqualTo(429);
    }

    @Test
    void countsEachUserApart() throws Exception {
        assertThat(call(as("ana")).getStatus()).isEqualTo(200);
        assertThat(call(as("luis")).getStatus()).isEqualTo(200);
        assertThat(call(as("ana")).getStatus()).isEqualTo(429);
    }

    @Test
    void doesNotCountAPathWithoutRule() throws Exception {
        call(from("/actuator/health", "9.9.9.9"));
        assertThat(counters).isEmpty();
    }

    @Test
    void letsTheRequestsPassWithoutRedis() throws Exception {
        when(values.increment(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        call(from(SIGNUP, "9.9.9.9"));
        assertThat(call(from(SIGNUP, "9.9.9.9")).getStatus()).isEqualTo(200);
    }

    /** As in QA: the client, then the addresses that the load balancer and Caddy add. */
    private static MockHttpServletRequest from(String path, String clients) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.addHeader("X-Forwarded-For", clients + ", 10.0.0.1, 10.0.0.2");
        return request;
    }

    private static MockHttpServletRequest as(String user) {
        MockHttpServletRequest request = from("/api/v1/me", "9.9.9.9");
        request.setUserPrincipal(() -> user);
        return request;
    }

    private MockHttpServletResponse call(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        new RateLimitFilter(redis, new ApiErrorWriter(JsonMapper.builder().build()), 3,
                Clock.fixed(now, ZoneOffset.UTC), RULES).doFilter(request, response, new MockFilterChain());
        return response;
    }
}
