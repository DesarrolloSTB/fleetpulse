package com.fleetpulse.assistant.adapters.in.scheduler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.EmbeddingUnavailableException;
import com.fleetpulse.assistant.application.port.out.KnowledgePort;
import com.fleetpulse.assistant.application.usecase.IndexKnowledgeUseCase;
import org.junit.jupiter.api.Test;

class KnowledgeIndexJobTest {
    private final EmbeddingPort embeddings = mock(EmbeddingPort.class);
    private final KnowledgePort knowledge = mock(KnowledgePort.class);
    private final KnowledgeIndexJob job = new KnowledgeIndexJob(
            embeddings, Runnable::run, new IndexKnowledgeUseCase(embeddings, knowledge));

    @Test
    void savesTheGuidesOfTheService() {
        when(embeddings.isAvailable()).thenReturn(true);

        job.index();

        verify(knowledge).save(argThat(document -> document.source().equals("knowledge/phone-gps.md#phone-as-gps")), any());
    }

    @Test
    void doesNothingWithoutAnEmbeddingModel() {
        job.index();

        verifyNoInteractions(knowledge);
    }

    @Test
    void waitsForTheNextRunWhenTheModelFails() {
        when(embeddings.isAvailable()).thenReturn(true);
        when(embeddings.embed(any())).thenThrow(new EmbeddingUnavailableException());

        assertDoesNotThrow(job::index);
    }
}
