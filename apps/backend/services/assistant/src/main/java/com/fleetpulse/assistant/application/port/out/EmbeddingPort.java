package com.fleetpulse.assistant.application.port.out;

public interface EmbeddingPort {
    boolean isAvailable();

    float[] embed(String text);
}
