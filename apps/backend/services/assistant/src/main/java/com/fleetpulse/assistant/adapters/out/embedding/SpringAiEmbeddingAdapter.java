package com.fleetpulse.assistant.adapters.out.embedding;

import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.EmbeddingUnavailableException;
import org.springframework.ai.embedding.EmbeddingModel;

public class SpringAiEmbeddingAdapter implements EmbeddingPort {
    private final EmbeddingModel model;

    public SpringAiEmbeddingAdapter(EmbeddingModel model) {
        this.model = model;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public float[] embed(String text) {
        float[] embedding;
        try {
            embedding = model.embed(text);
        } catch (RuntimeException exception) {
            throw new EmbeddingUnavailableException(exception);
        }
        if (embedding.length != 1536) {
            throw new EmbeddingUnavailableException(
                    new IllegalStateException("Embedding model did not return 1536 dimensions"));
        }
        return embedding;
    }
}
