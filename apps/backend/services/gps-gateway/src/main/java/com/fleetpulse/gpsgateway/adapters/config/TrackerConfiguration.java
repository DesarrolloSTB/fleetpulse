package com.fleetpulse.gpsgateway.adapters.config;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishIgnitionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.application.usecase.IngestPhonePositionsUseCase;
import com.fleetpulse.gpsgateway.application.usecase.IngestTrackerDataUseCase;
import com.fleetpulse.gpsgateway.application.usecase.RecordPhoneStopUseCase;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TrackerConfiguration {

    @Bean
    IngestTrackerDataUseCase ingestTrackerDataUseCase(
            FindDeviceByImeiPort devices,
            PublishPositionPort positions,
            PublishIgnitionPort ignitions,
            SavePositionPort history) {
        return new IngestTrackerDataUseCase(devices, positions, ignitions, history, Clock.systemUTC());
    }

    @Bean
    IngestPhonePositionsUseCase ingestPhonePositionsUseCase(
            TrackerTokenPort tokens, IngestTrackerDataUseCase tracker) {
        return new IngestPhonePositionsUseCase(tokens, tracker, Clock.systemUTC());
    }

    @Bean
    RecordPhoneStopUseCase recordPhoneStopUseCase(TrackerTokenPort tokens, RecordStopPort stops) {
        return new RecordPhoneStopUseCase(tokens, stops);
    }
}
