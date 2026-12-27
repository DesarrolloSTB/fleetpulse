package com.fleetpulse.coreapi.adapters.config;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.PushPort;
import com.fleetpulse.coreapi.application.port.out.SosPhonePort;
import com.fleetpulse.coreapi.application.usecase.AnswerAlertUseCase;
import com.fleetpulse.coreapi.application.usecase.ListAlertsUseCase;
import com.fleetpulse.coreapi.application.usecase.MonitorAlertsUseCase;
import com.fleetpulse.coreapi.application.usecase.RingPhonesUseCase;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AlertConfiguration {
    @Bean
    MonitorAlertsUseCase monitorAlertsUseCase(AlertPort alerts, LiveStatePort liveStates) {
        return new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy());
    }

    @Bean
    ListAlertsUseCase listAlertsUseCase(AccountPort accounts, AlertPort alerts) {
        return new ListAlertsUseCase(accounts, alerts);
    }

    @Bean
    AnswerAlertUseCase answerAlertUseCase(AlertPort alerts) {
        return new AnswerAlertUseCase(alerts);
    }

    @Bean
    RingPhonesUseCase ringPhonesUseCase(SosPhonePort phones, PushPort push) {
        return new RingPhonesUseCase(phones, push);
    }
}
