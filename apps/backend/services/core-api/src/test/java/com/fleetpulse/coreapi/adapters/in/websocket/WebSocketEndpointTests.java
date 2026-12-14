package com.fleetpulse.coreapi.adapters.in.websocket;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * FTW-60: the {@code /ws} handshake reaches the WebSocket handler without a bearer header (the
 * token is checked later, on the STOMP CONNECT). A plain GET is not an upgrade, so the handler
 * itself answers 400 instead of security answering 401.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ws-endpoint-test",
        "management.health.redis.enabled=false",
        "management.health.mongodb.enabled=false"})
@AutoConfigureMockMvc
class WebSocketEndpointTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @Test
    void handshakeIsNotBlockedBySecurity() throws Exception {
        mvc.perform(get("/ws")).andExpect(status().isBadRequest());
    }
}
