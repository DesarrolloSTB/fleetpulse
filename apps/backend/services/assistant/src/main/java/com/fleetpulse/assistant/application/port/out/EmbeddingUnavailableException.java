package com.fleetpulse.assistant.application.port.out;

public class EmbeddingUnavailableException extends RuntimeException {
    public EmbeddingUnavailableException() {
        super("The assistant has no embedding model configured");
    }

    public EmbeddingUnavailableException(Throwable cause) {
        super("The embedding model did not answer", cause);
    }
}
