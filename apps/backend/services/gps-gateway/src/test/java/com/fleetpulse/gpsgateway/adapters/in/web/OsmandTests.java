package com.fleetpulse.gpsgateway.adapters.in.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.gpsgateway.adapters.out.persistence.JdbcDeviceDirectoryTests;
import com.fleetpulse.gpsgateway.application.port.out.FindMovementPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishStatusPort;
import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import java.time.Instant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The real controller, use case and JDBC lookup against H2, as Traccar Client calls them. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:osmand-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MockitoBean(types = {FindMovementPort.class, PublishPositionPort.class, PublishStatusPort.class,
        SavePositionPort.class, RecordStopPort.class})
class OsmandTests {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;

    private final String now = String.valueOf(Instant.now().getEpochSecond());

    @BeforeAll
    void seedDatabase() {
        JdbcDeviceDirectoryTests.seedDevice(jdbc);
    }

    @Test
    void traccarClientPostIsAccepted() throws Exception {
        mvc.perform(post(OsmandController.PATH).queryParam("id", JdbcDeviceDirectoryTests.IMEI)
                        .queryParam("lat", "-0.22").queryParam("lon", "-78.49").queryParam("timestamp", now)
                        .queryParam("speed", "12.5").queryParam("bearing", "90").queryParam("altitude", "2800"))
                .andExpect(status().isOk());
    }

    @Test
    void getWithTrailingSlashIsAccepted() throws Exception {
        mvc.perform(get(OsmandController.PATH + "/").queryParam("id", JdbcDeviceDirectoryTests.IMEI)
                        .queryParam("lat", "-0.22").queryParam("lon", "-78.49").queryParam("timestamp", now))
                .andExpect(status().isOk());
    }

    @Test
    void unknownImeiIsNotFound() throws Exception {
        mvc.perform(post(OsmandController.PATH).queryParam("id", "000000000000000")
                        .queryParam("lat", "0").queryParam("lon", "0").queryParam("timestamp", now))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DEVICE_NOT_FOUND"));
    }

    @Test
    void missingOrMalformedDataIsABadRequest() throws Exception {
        mvc.perform(post(OsmandController.PATH).queryParam("id", JdbcDeviceDirectoryTests.IMEI)
                        .queryParam("lat", "-0.22").queryParam("timestamp", now))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_POSITION"));
        mvc.perform(post(OsmandController.PATH).queryParam("id", JdbcDeviceDirectoryTests.IMEI)
                        .queryParam("lat", "north").queryParam("lon", "0").queryParam("timestamp", now))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Parameter 'lat' is not a number"));
        mvc.perform(post(OsmandController.PATH).queryParam("id", JdbcDeviceDirectoryTests.IMEI)
                        .queryParam("lat", "95").queryParam("lon", "0").queryParam("timestamp", now))
                .andExpect(status().isBadRequest());
    }

    @Test
    void controlCharactersInIdAreABadRequestWithoutEchoingInput() throws Exception {
        mvc.perform(post(OsmandController.PATH).queryParam("id", "'\"\0<scrIpt>test")
                        .queryParam("lat", "-0.22").queryParam("lon", "-78.49").queryParam("timestamp", now))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_POSITION"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("scrIpt"))));
    }
}
