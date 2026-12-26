package com.fleetpulse.assistant.domain.mcp;

/** Typed domain failure for read-only fleet MCP tool authorization and input validation. */
public class FleetToolException extends RuntimeException {

    public enum Reason {
        UNAUTHORIZED_ROLE,
        ACCOUNT_NOT_FOUND,
        BUSINESS_PLAN_REQUIRED,
        ACCOUNT_NOT_ACTIVE,
        INVALID_INPUT,
        VEHICLE_NOT_FOUND
    }

    private final Reason reason;

    public FleetToolException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
