package com.fleetpulse.assistant.adapters.in.web;

import com.fleetpulse.assistant.adapters.config.AssistantRagProperties;
import com.fleetpulse.assistant.application.usecase.FleetMcpToolsUseCase;
import com.fleetpulse.assistant.application.usecase.SearchKnowledgeUseCase;
import com.fleetpulse.assistant.domain.assistant.KnowledgeResult;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class SearchController {
    public static final String PATH = "/assistant/search";
    private static final int MAX_QUERY_LENGTH = 200;
    private final SearchKnowledgeUseCase searchKnowledge;
    private final AssistantRagProperties rag;
    private final FleetMcpToolsUseCase fleet;

    public SearchController(SearchKnowledgeUseCase searchKnowledge, AssistantRagProperties rag,
                            FleetMcpToolsUseCase fleet) {
        this.searchKnowledge = searchKnowledge;
        this.rag = rag;
        this.fleet = fleet;
    }

    @PostMapping(PATH)
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    SearchResponse search(@AuthenticationPrincipal Jwt token, @RequestBody SearchRequest request) {
        String subject = token.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "token has no subject");
        }
        if (request.query() == null || request.query().isBlank()
                || request.query().length() > MAX_QUERY_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "query is required and must be at most 200 characters");
        }
        int limit = request.limit() == null ? rag.defaultLimit() : request.limit();
        if (limit < 1 || limit > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and 20");
        }
        fleet.authorizeBusinessCaller(subject, List.of("ACCOUNT_ADMIN"));
        List<SearchItem> items = searchKnowledge.execute(subject, request.query(), limit).stream()
                .map(SearchController::toItem)
                .toList();
        return new SearchResponse(items);
    }

    private static SearchItem toItem(KnowledgeResult result) {
        return new SearchItem(result.source(), result.snippet(), result.score());
    }

    record SearchRequest(@Nullable String query, @Nullable Integer limit) {
    }

    record SearchItem(String source, String snippet, double score) {
    }

    record SearchResponse(List<SearchItem> items) {
    }
}
