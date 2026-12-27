package com.fleetpulse.coreapi.adapters.config;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.PrivateTrackPort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase;
import com.fleetpulse.coreapi.application.usecase.GetVehicleStatsUseCase;
import com.fleetpulse.coreapi.application.usecase.ListHistoryUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class TrackingConfiguration {

    @Bean
    GetVehicleHistoryUseCase vehicleHistory(UserProfilePort profiles, VehicleCatalogPort vehicles, VehicleHistoryPort history) {
        return new GetVehicleHistoryUseCase(profiles, vehicles, history, Clock.systemUTC());
    }

    @Bean
    GetVehicleStatsUseCase vehicleStats(
            UserProfilePort profiles, VehicleCatalogPort vehicles, VehicleHistoryPort history, AlertPort alerts) {
        return new GetVehicleStatsUseCase(profiles, vehicles, history, alerts, Clock.systemUTC());
    }

    @Bean
    ListHistoryUseCase listHistory(UserProfilePort profiles, TripPort trips, AlertPort alerts) {
        return new ListHistoryUseCase(profiles, trips, alerts, Clock.systemUTC());
    }

    @Bean
    ResolvePublicTrackUseCase resolvePublicTrackUseCase(ShareLinkPort shareLinks, LiveStatePort liveStatePort,
                                                        PrivateTrackPort privateTracks, VehicleHistoryPort history) {
        return new ResolvePublicTrackUseCase(shareLinks, liveStatePort, privateTracks, history, Clock.systemUTC());
    }

    @Bean
    ManageVehicleShareLinksUseCase manageVehicleShareLinksUseCase(
            UserProfilePort profiles,
            VehicleCatalogPort vehicles,
            ShareLinkPort shareLinks, ApplicationEventPublisher events) {
        return new ManageVehicleShareLinksUseCase(profiles, vehicles, shareLinks, Clock.systemUTC(), events::publishEvent);
    }
}
