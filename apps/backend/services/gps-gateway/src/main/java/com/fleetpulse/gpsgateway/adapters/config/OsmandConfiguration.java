package com.fleetpulse.gpsgateway.adapters.config;

import com.fleetpulse.gpsgateway.application.usecase.IngestOsmandPositionUseCase;
import com.fleetpulse.gpsgateway.application.usecase.IngestTrackerDataUseCase;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OsmandConfiguration {

    @Bean
    IngestOsmandPositionUseCase ingestOsmandPositionUseCase(IngestTrackerDataUseCase tracker) {
        return new IngestOsmandPositionUseCase(tracker, Clock.systemUTC());
    }
}
