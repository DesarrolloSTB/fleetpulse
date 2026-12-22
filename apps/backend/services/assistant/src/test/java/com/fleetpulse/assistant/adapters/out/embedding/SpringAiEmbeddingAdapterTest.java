package com.fleetpulse.assistant.adapters.out.embedding;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fleetpulse.assistant.application.port.out.EmbeddingUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;

class SpringAiEmbeddingAdapterTest {
    private final EmbeddingModel model = mock(EmbeddingModel.class);
    private final SpringAiEmbeddingAdapter adapter = new SpringAiEmbeddingAdapter(model);

    @Test
    void returnsTheVectorOfTheModel() {
        float[] vector = new float[1536];
        when(model.embed("hello")).thenReturn(vector);

        assertSame(vector, adapter.embed("hello"));
    }

    @Test
    void reportsAModelThatFailsOrReturnsAnotherSize() {
        when(model.embed("down")).thenThrow(new IllegalStateException("timeout"));
        when(model.embed("small")).thenReturn(new float[3]);

        assertThrows(EmbeddingUnavailableException.class, () -> adapter.embed("down"));
        assertThrows(EmbeddingUnavailableException.class, () -> adapter.embed("small"));
    }
}
