package com.fleetpulse.assistant.adapters.out.context;

import com.fleetpulse.assistant.application.port.out.LoadFleetContextPort;

/**
 * FTW-78: stub fleet context. RAG over pgvector and the real per-account vehicle summary land in
 * FTW-80; until then the context is static and empty, and the system prompt tells the model to
 * say it doesn't know outside the context.
 */
public class StubFleetContextAdapter implements LoadFleetContextPort {

    static final String CONTEXT = "(no fleet data loaded yet; RAG arrives in FTW-80)";

    @Override
    public String loadFor(String subject) {
        return CONTEXT;
    }
}
