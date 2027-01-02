package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.PushPort;
import com.fleetpulse.coreapi.application.port.out.SosPhonePort;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.PhoneAlert;
import com.fleetpulse.coreapi.domain.sos.PushResult;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The SOS on the phones (FTW-120). */
class RingPhonesUseCaseTest {
    private final SosPhonePort phones = mock();
    private final PushPort push = mock();
    private final RingPhonesUseCase ring = new RingPhonesUseCase(phones, push);
    private final PhoneAlert alert = new PhoneAlert(UUID.randomUUID(), AlertType.SOS, UUID.randomUUID(), "ABC-1234", false,
            true, List.of("admin", "owner"));

    @BeforeEach
    void anSosIsWaiting() {
        when(push.enabled()).thenReturn(true);
        when(phones.findPending(anyInt())).thenReturn(List.of(alert));
        when(push.send(any(), any())).thenReturn(PushResult.SENT);
    }

    @Test
    void ringsEachPhoneAndMarksTheSos() {
        assertThat(ring.execute(10)).isEqualTo(1);

        verify(push).send("admin", alert);
        verify(push).send("owner", alert);
        verify(phones).markSent(alert);
    }

    @Test
    void forgetsThePhoneWithoutTheAppAndTheOthersRing() {
        when(push.send("admin", alert)).thenReturn(PushResult.GONE);

        assertThat(ring.execute(10)).isEqualTo(1);

        verify(phones).forget("admin");
        verify(push).send("owner", alert);
        verify(phones).markSent(alert);
    }

    @Test
    void triesAgainLaterWhenGoogleDoesNotAnswer() {
        when(push.send("admin", alert)).thenReturn(PushResult.FAILED);

        assertThat(ring.execute(10)).isZero();

        verify(push).send("owner", alert);
        verify(phones, never()).markSent(any());
        verify(phones, never()).forget(any());
    }

    @Test
    void doesNothingWithoutTheKey() {
        when(push.enabled()).thenReturn(false);

        assertThat(ring.execute(10)).isZero();

        verifyNoInteractions(phones);
    }
}
