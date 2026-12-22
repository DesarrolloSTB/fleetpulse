package com.fleetpulse.assistant.application.port.out;

public interface IndexLockPort {
    void runIfAvailable(Runnable action);
}
