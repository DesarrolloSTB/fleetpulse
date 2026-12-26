package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.AddressPort;
import com.fleetpulse.coreapi.domain.place.Address;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:addresses")
@AutoConfigureMockMvc
class AddressesControllerTests {
    private static final String QUITO = "?lat=-0.201&lon=-78.492";

    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean AddressPort addresses;

    @Test
    void answersTheStreetTheNearPlaceAndTheCity() throws Exception {
        when(addresses.find(-0.201, -78.492)).thenReturn(new Address("Avenida Amazonas", "Parque El Ejido", "Quito"));

        expect(QUITO, 200, "{\"street\":\"Avenida Amazonas\",\"nearPlace\":\"Parque El Ejido\",\"city\":\"Quito\"}");
    }

    @Test
    void answersAnEmptyObjectWithoutData() throws Exception {
        when(addresses.find(anyDouble(), anyDouble())).thenReturn(Address.UNKNOWN);

        expect(QUITO, 200, "{}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"?lat=90.1&lon=0", "?lat=0&lon=-180.1", "?lat=NaN&lon=0", "?lat=north&lon=0", "?lat=0"})
    void rejectsAWrongPosition(String query) throws Exception {
        mvc.perform(get("/api/v1/addresses" + query).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DRIVER"))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(addresses);
    }

    @Test
    void needsASession() throws Exception {
        mvc.perform(get("/api/v1/addresses" + QUITO)).andExpect(status().isUnauthorized());
        verifyNoInteractions(addresses);
    }

    private void expect(String query, int status, String json) throws Exception {
        mvc.perform(get("/api/v1/addresses" + query).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DRIVER"))))
                .andExpect(status().is(status))
                .andExpect(content().json(json, JsonCompareMode.STRICT));
    }
}
