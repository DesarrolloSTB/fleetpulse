package com.fleetpulse.coreapi.adapters.config;

import com.fleetpulse.coreapi.application.port.out.CustomerPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.RouteCalculatorPort;
import com.fleetpulse.coreapi.application.port.out.RouteWayPort;
import com.fleetpulse.coreapi.application.port.out.SavedRoutePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.application.usecase.ExpectArrivalsUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageCustomersUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageRouteWaysUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageRoutesUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageTripsUseCase;
import com.fleetpulse.coreapi.application.usecase.MeasureTripsUseCase;
import com.fleetpulse.coreapi.application.usecase.MonitorTripsUseCase;
import com.fleetpulse.coreapi.application.usecase.TripAccess;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TripConfiguration {

    @Bean
    TripAccess tripAccess(UserProfilePort profiles) {
        return new TripAccess(profiles);
    }

    @Bean
    ManageCustomersUseCase manageCustomersUseCase(TripAccess access, CustomerPort customers) {
        return new ManageCustomersUseCase(access, customers);
    }

    @Bean
    ManageRoutesUseCase manageRoutesUseCase(TripAccess access, SavedRoutePort routes,
                                            RouteCalculatorPort calculator) {
        return new ManageRoutesUseCase(access, routes, calculator);
    }

    @Bean
    ManageRouteWaysUseCase manageRouteWaysUseCase(TripAccess access, RouteWayPort ways) {
        return new ManageRouteWaysUseCase(access, ways);
    }

    @Bean
    ManageTripsUseCase manageTripsUseCase(TripPort trips, SavedRoutePort routes, CustomerPort customers,
                                          TripAccess access, UserProfilePort profiles, LiveStatePort positions,
                                          VehicleCatalogPort vehicles) {
        return new ManageTripsUseCase(trips, routes, customers, access, profiles, positions, vehicles, Clock.systemUTC());
    }

    @Bean
    MonitorTripsUseCase monitorTripsUseCase(TripPort trips, LiveStatePort positions) {
        return new MonitorTripsUseCase(trips, positions, Clock.systemUTC());
    }

    @Bean
    ExpectArrivalsUseCase expectArrivalsUseCase(TripPort trips, LiveStatePort positions, VehicleHistoryPort history) {
        return new ExpectArrivalsUseCase(trips, positions, history, Clock.systemUTC());
    }

    @Bean
    MeasureTripsUseCase measureTripsUseCase(TripPort trips, VehicleHistoryPort history, RouteWayPort ways) {
        return new MeasureTripsUseCase(trips, history, ways, Clock.systemUTC());
    }
}
