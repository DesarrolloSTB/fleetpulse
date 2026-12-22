package com.fleetpulse.assistant.adapters.in.scheduler;

import com.fleetpulse.assistant.application.port.out.ClosedAlertQueue;
import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public record ClosedAlertIndexJob(ClosedAlertQueue queue, EmbeddingPort embeddings) {

    @Scheduled(fixedDelay = 5000)
    public void index() {
        if (!embeddings.isAvailable()) {
            return;
        }
        for (int i = 0; i < 10; i++) {
            queue.collectOne();
            if (!queue.indexOne(embeddings::embed)) {
                break;
            }
        }
    }
}
