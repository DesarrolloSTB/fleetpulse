package com.fleetpulse.coreapi.adapters.config;

import com.fleetpulse.coreapi.application.port.out.ZonePort;
import com.fleetpulse.coreapi.application.usecase.ManageZonesUseCase;
import com.fleetpulse.coreapi.application.usecase.TripAccess;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ZoneConfiguration {
    @Bean
    ManageZonesUseCase manageZonesUseCase(TripAccess access, ZonePort zones) {
        return new ManageZonesUseCase(access, zones, Clock.systemUTC());
    }
}
