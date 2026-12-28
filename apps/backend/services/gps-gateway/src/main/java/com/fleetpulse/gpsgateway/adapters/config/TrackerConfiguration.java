package com.fleetpulse.gpsgateway.adapters.config;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.FindMovementPort;
import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishStatusPort;
import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import com.fleetpulse.gpsgateway.application.port.out.SaveSosPort;
import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.application.usecase.AnswerAboardUseCase;
import com.fleetpulse.gpsgateway.application.usecase.IngestPhonePositionsUseCase;
import com.fleetpulse.gpsgateway.application.usecase.IngestTrackerDataUseCase;
import com.fleetpulse.gpsgateway.application.usecase.PressPanicButtonUseCase;
import com.fleetpulse.gpsgateway.application.usecase.RecordPhoneStopUseCase;
import com.fleetpulse.gpsgateway.application.usecase.SendPhoneSosUseCase;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TrackerConfiguration {

    @Bean
    IngestTrackerDataUseCase ingestTrackerDataUseCase(
            FindDeviceByImeiPort devices,
            FindMovementPort movements,
            PublishPositionPort positions,
            PublishStatusPort statuses,
            SavePositionPort history,
            GpsTracePort traces) {
        return new IngestTrackerDataUseCase(devices, movements, positions, statuses, history, traces, Clock.systemUTC());
    }

    @Bean
    IngestPhonePositionsUseCase ingestPhonePositionsUseCase(
            TrackerTokenPort tokens, IngestTrackerDataUseCase tracker, GpsTracePort traces) {
        return new IngestPhonePositionsUseCase(tokens, tracker, traces, Clock.systemUTC());
    }

    @Bean
    RecordPhoneStopUseCase recordPhoneStopUseCase(TrackerTokenPort tokens, RecordStopPort stops, GpsTracePort traces) {
        return new RecordPhoneStopUseCase(tokens, stops, traces);
    }

    @Bean
    AnswerAboardUseCase answerAboardUseCase(
            TrackerTokenPort tokens, IngestTrackerDataUseCase tracker, GpsTracePort traces) {
        return new AnswerAboardUseCase(tokens, tracker, traces, Clock.systemUTC());
    }

    @Bean
    SendPhoneSosUseCase sendPhoneSosUseCase(TrackerTokenPort tokens, SaveSosPort events) {
        return new SendPhoneSosUseCase(tokens, events, Clock.systemUTC());
    }

    @Bean
    PressPanicButtonUseCase pressPanicButtonUseCase(FindDeviceByImeiPort devices, SaveSosPort events) {
        return new PressPanicButtonUseCase(devices, events, Clock.systemUTC());
    }
}
