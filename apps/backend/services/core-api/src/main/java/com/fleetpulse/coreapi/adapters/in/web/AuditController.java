package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.AuditApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.AuditEvent;
import com.fleetpulse.coreapi.application.port.out.AuditEventPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AuditController implements AuditApi {
    private final UserProfilePort profiles;
    private final AuditEventPort events;

    AuditController(UserProfilePort profiles, AuditEventPort events) {
        this.profiles = profiles;
        this.events = events;
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<List<AuditEvent>> listAuditEvents() {
        UserProfile caller = profiles.findBySubject(CurrentUser.subject())
                .filter(profile -> "ACCOUNT_ADMIN".equals(profile.role()))
                .orElseThrow(AuditForbidden::new);
        return ResponseEntity.ok(events.listByAccount(caller.accountId()).stream()
                .map(e -> new AuditEvent(e.eventId(), e.accountId(), e.actorId(), e.action().name(),
                        e.targetType(), e.targetId(), e.at().atOffset(ZoneOffset.UTC)))
                .toList());
    }

    @ExceptionHandler(AuditForbidden.class)
    ResponseEntity<ErrorResponse> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ErrorResponse("AUDIT_FORBIDDEN", "Account administrator access is required"));
    }

    private static final class AuditForbidden extends RuntimeException {
    }
}
