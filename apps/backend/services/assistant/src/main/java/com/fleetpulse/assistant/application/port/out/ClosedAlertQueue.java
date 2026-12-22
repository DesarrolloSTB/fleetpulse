package com.fleetpulse.assistant.application.port.out;

import java.util.function.Function;

public interface ClosedAlertQueue {
    void collectOne();

    boolean indexOne(Function<String, float[]> embed);
}
