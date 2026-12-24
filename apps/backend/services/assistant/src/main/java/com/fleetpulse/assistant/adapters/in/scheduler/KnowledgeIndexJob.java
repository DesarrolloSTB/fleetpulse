package com.fleetpulse.assistant.adapters.in.scheduler;

import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.IndexLockPort;
import com.fleetpulse.assistant.application.usecase.IndexKnowledgeUseCase;
import com.fleetpulse.assistant.application.usecase.MarkdownChunker;
import com.fleetpulse.assistant.domain.assistant.KnowledgeDocument;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

@Component
public class KnowledgeIndexJob {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeIndexJob.class);
    private final EmbeddingPort embeddings;
    private final IndexLockPort lock;
    private final IndexKnowledgeUseCase indexer;
    private final MarkdownChunker chunker = new MarkdownChunker();

    public KnowledgeIndexJob(
            EmbeddingPort embeddings,
            IndexLockPort lock,
            IndexKnowledgeUseCase indexer) {
        this.embeddings = embeddings;
        this.lock = lock;
        this.indexer = indexer;
    }

    /** At the start, and every hour to finish what a provider error left out. Unchanged texts are skipped. */
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void index() {
        if (!embeddings.isAvailable()) {
            return;
        }
        try {
            List<KnowledgeDocument> documents = loadDocuments();
            lock.runIfAvailable(() -> indexer.execute(documents));
        } catch (RuntimeException | IOException exception) {
            log.warn("Knowledge indexing failed", exception);
        }
    }

    private List<KnowledgeDocument> loadDocuments() throws IOException {
        Resource[] resources = new PathMatchingResourcePatternResolver().getResources("classpath*:knowledge/*.md");
        return Arrays.stream(resources)
                .map(resource -> read(resource))
                .flatMap(documents -> documents.stream())
                .toList();
    }

    private List<KnowledgeDocument> read(Resource resource) {
        try (var input = resource.getInputStream()) {
            String markdown = StreamUtils.copyToString(input, StandardCharsets.UTF_8);
            String filename = resource.getFilename();
            if (filename == null) {
                throw new IllegalStateException("Knowledge document has no filename");
            }
            return chunker.chunk(filename, markdown);
        } catch (IOException exception) {
            throw new IllegalStateException("Knowledge document could not be read", exception);
        }
    }
}
