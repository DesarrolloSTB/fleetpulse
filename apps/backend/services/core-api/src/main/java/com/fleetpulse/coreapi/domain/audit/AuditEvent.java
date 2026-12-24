package com.fleetpulse.coreapi.domain.audit;

import java.time.Instant;
import java.util.UUID;

public record AuditEvent(UUID eventId, UUID accountId, String actorId, Action action,
                         String targetType, UUID targetId, Instant at) {
    public enum Action {
        USER_CREATED("USER"), USER_UPDATED("USER"), USER_DELETED("USER"), PASSWORD_RESET("USER"),
        VEHICLE_CREATED("VEHICLE"), VEHICLE_UPDATED("VEHICLE"),
        VEHICLE_ARCHIVED("VEHICLE"), VEHICLE_RESTORED("VEHICLE"),
        SHARE_LINK_CREATED("SHARE_LINK"), SHARE_LINK_REVOKED("SHARE_LINK");

        private final String targetType;

        Action(String targetType) {
            this.targetType = targetType;
        }
    }

    public static AuditEvent of(UUID accountId, String actorId, Action action, UUID targetId) {
        return new AuditEvent(UUID.randomUUID(), accountId, actorId, action, action.targetType, targetId, Instant.now());
    }
}
