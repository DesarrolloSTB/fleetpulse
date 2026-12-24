package com.fleetpulse.assistant.application.usecase;

import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import com.fleetpulse.assistant.domain.assistant.ChatMessage.Role;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes the daily fleet report summary with the LLM while the exact counts stay in code.
 */
public final class DailyReportText {
    private static final Logger LOG = LoggerFactory.getLogger(DailyReportText.class);
    private static final String PROMPT = "Write a short summary in English of at most 80 words for a fleet manager, "
            + "from the event types and counts given. Use plain text, no digits because the exact counts are printed "
            + "below it, and do not invent causes, vehicles or places.";
    private final ChatModelPort model;

    public DailyReportText(ChatModelPort model) {
        this.model = model;
    }

    public String render(Map<String, Long> counts) {
        if (counts.isEmpty()) {
            return "No events yesterday\n\nTotal events: 0";
        }
        String facts = counts.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + ": " + entry.getValue()).collect(Collectors.joining("\n"));
        try {
            String reply = model.complete(List.of(
                    new ChatMessage(Role.SYSTEM, PROMPT), new ChatMessage(Role.USER, facts))).strip();
            if (acceptable(reply)) {
                LOG.info("Generated daily report summary");
                return reply + "\n\n" + facts;
            }
        } catch (RuntimeException unavailable) {
            LOG.warn("Daily report model call failed: {}", unavailable.getClass().getSimpleName());
        }
        LOG.info("Using daily report counts only");
        return "Summary not available\n\n" + facts;
    }

    private static boolean acceptable(String reply) {
        return !reply.isEmpty() && reply.split("\\s+").length <= 120
                && reply.chars().noneMatch(Character::isDigit);
    }
}
