package com.fleetpulse.assistant.adapters.in.web;

import com.fleetpulse.assistant.application.usecase.AskAssistantUseCase;
import com.fleetpulse.assistant.application.usecase.FleetMcpToolsUseCase;
import com.fleetpulse.assistant.domain.assistant.AssistantAnswer;
import com.fleetpulse.assistant.domain.assistant.AnswerSource;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * FTW-78: {@code POST /assistant/ask} of the contract ({@code paths/assistant.yaml}), reached
 * through the gateway route {@code /assistant/**}. The account/user id is the {@code sub} of the
 * Keycloak JWT, never a field of the request body.
 */
@RestController
public class AssistantController {

    public static final String PATH = "/assistant/ask";

    /** Contract: {@code AskInput.question} has maxLength 500. */
    static final int MAX_QUESTION_LENGTH = 500;

    /** The id is a memory key: a bound keeps a client from filling the memory with huge keys. */
    static final int MAX_CONVERSATION_ID_LENGTH = 64;

    private final AskAssistantUseCase askAssistant;
    private final FleetMcpToolsUseCase fleet;

    public AssistantController(AskAssistantUseCase askAssistant, FleetMcpToolsUseCase fleet) {
        this.askAssistant = askAssistant;
        this.fleet = fleet;
    }

    @PostMapping(PATH)
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    AskResponse ask(@AuthenticationPrincipal Jwt token, @RequestBody AskRequest request) {
        String subject = token.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "token has no subject");
        }
        String question = request.question();
        if (question == null || question.isBlank() || question.length() > MAX_QUESTION_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "question is required and must be at most 500 characters");
        }

        String conversationId = request.conversationId();
        if (conversationId != null && conversationId.length() > MAX_CONVERSATION_ID_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "conversationId must be at most 64 characters");
        }

        fleet.authorizeBusinessCaller(subject, List.of("ACCOUNT_ADMIN"));
        AssistantAnswer answer = askAssistant.execute(subject, question, request.conversationId());
        return new AskResponse(answer.answer(), answer.conversationId(), answer.sources());
    }

    record AskRequest(String question, String conversationId) {
    }

    record AskResponse(String answer, String conversationId, List<AnswerSource> sources) {
    }
}
