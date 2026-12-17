package com.fleetpulse.assistant.application.port.out;

/**
 * Outbound port: summary of the fleet of the account of the given Keycloak subject, injected into
 * the system prompt. Stub until RAG over pgvector lands (FTW-80).
 */
public interface LoadFleetContextPort {

    String loadFor(String subject);
}
