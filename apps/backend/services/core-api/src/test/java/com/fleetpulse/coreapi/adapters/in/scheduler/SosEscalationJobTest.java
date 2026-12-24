package com.fleetpulse.coreapi.adapters.in.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** FTW-74: the scheduled job escalates one batch, with or without pending alerts. */
class SosEscalationJobTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void escalatesOneBatch(int escalated) {
        SosRepositoryPort sosRepo = mock(SosRepositoryPort.class);
        when(sosRepo.escalateUnattended(50)).thenReturn(escalated);

        new SosEscalationJob(sosRepo).escalateUnattended();

        verify(sosRepo).escalateUnattended(50);
    }
}
