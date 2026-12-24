package com.fleetpulse.assistant.adapters.in.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.fleetpulse.assistant.adapters.out.embedding.UnavailableEmbeddingAdapter;
import com.fleetpulse.assistant.application.port.out.ClosedAlertQueue;
import com.fleetpulse.assistant.domain.assistant.ClosedAlert;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClosedAlertIndexJobTest {
    @Test
    void missingKeyLeavesQueueUntouched() {
        var queue = mock(ClosedAlertQueue.class);
        new ClosedAlertIndexJob(queue, new UnavailableEmbeddingAdapter()).index();
        verifyNoInteractions(queue);
    }

    @Test
    void describesOnlyKnownDetails() {
        UUID id = UUID.randomUUID();
        assertThat(new ClosedAlert(id, id, "ABC", "OVER_SPEED", "92 km/h", "10:00", "10:15", "Quito").text())
                .isEqualTo("ABC: over speed alert, value 92 km/h at Quito, starting 10:00 and closing 10:15.");
        assertThat(new ClosedAlert(id, id, "ABC", "NO_SIGNAL", null, "10:00", "10:15", null).text())
                .isEqualTo("ABC: no signal alert, starting 10:00 and closing 10:15.");
    }
}
