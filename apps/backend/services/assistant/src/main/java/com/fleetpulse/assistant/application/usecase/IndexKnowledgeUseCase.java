package com.fleetpulse.assistant.application.usecase;

import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.KnowledgePort;
import com.fleetpulse.assistant.domain.assistant.KnowledgeDocument;
import java.util.List;

public class IndexKnowledgeUseCase {
    private final EmbeddingPort embeddings;
    private final KnowledgePort knowledge;

    public IndexKnowledgeUseCase(EmbeddingPort embeddings, KnowledgePort knowledge) {
        this.embeddings = embeddings;
        this.knowledge = knowledge;
    }

    public void execute(List<KnowledgeDocument> documents) {
        if (!embeddings.isAvailable()) {
            return;
        }
        for (KnowledgeDocument document : documents) {
            if (knowledge.textForSource(document.source()).filter(document.text()::equals).isPresent()) {
                continue;
            }
            knowledge.save(document, embeddings.embed(document.text()));
        }
    }
}
