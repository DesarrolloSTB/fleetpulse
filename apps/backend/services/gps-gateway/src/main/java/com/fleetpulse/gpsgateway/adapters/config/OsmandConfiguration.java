package com.fleetpulse.gpsgateway.adapters.config;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.usecase.IngestOsmandPositionUseCase;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OsmandConfiguration {

    @Bean
    IngestOsmandPositionUseCase ingestOsmandPositionUseCase(
            FindDeviceByImeiPort devices,
            PublishPositionPort positions) {
        return new IngestOsmandPositionUseCase(devices, positions, Clock.systemUTC());
    }
}
