package com.fleetpulse.assistant.application.usecase;

import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.EmbeddingUnavailableException;
import com.fleetpulse.assistant.application.port.out.KnowledgePort;
import com.fleetpulse.assistant.domain.assistant.KnowledgeResult;
import java.util.List;

public class SearchKnowledgeUseCase {
    private final EmbeddingPort embeddings;
    private final KnowledgePort knowledge;
    private final double minimumScore;
    private final int defaultLimit;

    public SearchKnowledgeUseCase(
            EmbeddingPort embeddings, KnowledgePort knowledge, double minimumScore, int defaultLimit) {
        this.embeddings = embeddings;
        this.knowledge = knowledge;
        this.minimumScore = minimumScore;
        this.defaultLimit = defaultLimit;
    }

    public List<KnowledgeResult> execute(String subject, String query) {
        return execute(subject, query, defaultLimit);
    }

    public List<KnowledgeResult> execute(String subject, String query, int limit) {
        if (!embeddings.isAvailable()) {
            throw new EmbeddingUnavailableException();
        }
        var accountId = knowledge.accountForSubject(subject);
        if (accountId.isEmpty()) {
            return List.of();
        }
        return knowledge.search(accountId.orElseThrow(), embeddings.embed(query), limit, minimumScore);
    }
}
