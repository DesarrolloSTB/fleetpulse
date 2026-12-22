package com.fleetpulse.assistant.domain.assistant;

public record KnowledgeResult(String source, String text, double score) {
    public String snippet() {
        return text.length() <= 200 ? text : text.substring(0, 200);
    }
}
