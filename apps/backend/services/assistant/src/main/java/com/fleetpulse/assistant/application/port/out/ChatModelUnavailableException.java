package com.fleetpulse.assistant.application.port.out;

/** No answer from a language model: none is configured, or the provider failed or timed out. */
public class ChatModelUnavailableException extends RuntimeException {
    public ChatModelUnavailableException() {
        super("The assistant has no language model configured");
    }

    public ChatModelUnavailableException(Throwable cause) {
        super("The language model did not answer", cause);
    }
}
