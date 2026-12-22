package com.fleetpulse.assistant.adapters.out.embedding;

import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.EmbeddingUnavailableException;

public class UnavailableEmbeddingAdapter implements EmbeddingPort {
    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public float[] embed(String text) {
        throw new EmbeddingUnavailableException();
    }
}
