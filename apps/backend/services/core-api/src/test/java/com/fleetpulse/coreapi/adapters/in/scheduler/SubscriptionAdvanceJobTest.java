package com.fleetpulse.coreapi.adapters.in.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.usecase.AdvanceSubscriptionsUseCase;
import org.junit.jupiter.api.Test;

/** FTW-77: the scheduled job delegates the daily subscription transition. */
class SubscriptionAdvanceJobTest {

    @Test
    void runsTheDailyAdvance() {
        AdvanceSubscriptionsUseCase useCase = mock(AdvanceSubscriptionsUseCase.class);
        when(useCase.advanceDue()).thenReturn(2);

        new SubscriptionAdvanceJob(useCase).advanceSubscriptions();

        verify(useCase).advanceDue();
    }
}
