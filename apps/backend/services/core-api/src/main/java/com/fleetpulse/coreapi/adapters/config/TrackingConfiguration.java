package com.fleetpulse.coreapi.adapters.config;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class TrackingConfiguration {

    @Bean
    ResolvePublicTrackUseCase resolvePublicTrackUseCase(ShareLinkPort shareLinks, LiveStatePort liveStatePort) {
        return new ResolvePublicTrackUseCase(shareLinks, liveStatePort, Clock.systemUTC());
    }
}
