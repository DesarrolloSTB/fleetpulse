package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import java.util.List;
import java.util.UUID;

public interface AuditEventPort {
    void append(AuditEvent event);

    List<AuditEvent> listByAccount(UUID accountId);
}
