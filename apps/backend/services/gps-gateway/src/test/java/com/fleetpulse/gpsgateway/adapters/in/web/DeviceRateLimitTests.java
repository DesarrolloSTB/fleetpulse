package com.fleetpulse.gpsgateway.adapters.in.web;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** A device over its 60 requests gets 429 and another one behind the same IP still works (FTW-318). */
@SpringBootTest(properties = "fleetpulse.ratelimit.enabled=true")
@AutoConfigureMockMvc
class DeviceRateLimitTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StringRedisTemplate redis;

    @Test
    void eachDeviceHasItsQuota() throws Exception {
        ValueOperations<String, String> values = mock();
        when(redis.opsForValue()).thenReturn(values);
        when(values.increment(anyString())).thenReturn(60L);
        when(values.increment(startsWith("ratelimit:service:tracker:imei:111:"))).thenReturn(61L);
        when(values.increment(startsWith("ratelimit:service:osmand:imei:111:"))).thenReturn(61L);

        mvc.perform(post("/api/v1/tracker/111/positions")).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        mvc.perform(post("/api/osmand").param("id", "111")).andExpect(status().isTooManyRequests());
        // No body and no position: the controller answers, not the limit.
        mvc.perform(post("/api/v1/tracker/222/positions")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/osmand").param("id", "222")).andExpect(status().isBadRequest());
    }
}
