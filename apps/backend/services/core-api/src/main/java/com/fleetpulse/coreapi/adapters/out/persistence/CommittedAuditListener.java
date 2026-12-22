package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.AuditEventPort;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class CommittedAuditListener {
    private static final Logger log = LoggerFactory.getLogger(CommittedAuditListener.class);
    private final AuditEventPort store;

    CommittedAuditListener(AuditEventPort store) {
        this.store = store;
    }

    // With no outer transaction, the JDBC adapter has already committed before publication.
    @TransactionalEventListener(fallbackExecution = true)
    public void record(AuditEvent event) {
        try {
            store.append(event);
        } catch (RuntimeException failure) {
            log.error("Audit append failed for event {} ({})", event.eventId(), failure.getClass().getSimpleName());
        }
    }
}
