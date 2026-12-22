package com.fleetpulse.assistant.application.port.out;

import com.fleetpulse.assistant.domain.assistant.KnowledgeDocument;
import com.fleetpulse.assistant.domain.assistant.KnowledgeResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KnowledgePort {
    Optional<UUID> accountForSubject(String subject);

    Optional<String> textForSource(String source);

    void save(KnowledgeDocument document, float[] embedding);

    List<KnowledgeResult> search(UUID accountId, float[] embedding, int limit, double minimumScore);
}
