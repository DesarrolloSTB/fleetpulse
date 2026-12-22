package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.mockito.Mockito.*;

import com.fleetpulse.coreapi.application.port.out.AuditEventPort;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.event.TransactionalEventListenerFactory;
import org.springframework.transaction.support.TransactionTemplate;

class CommittedAuditListenerTest {
    @Test
    void writesOnlyAfterCommitAndToleratesStorageFailure() {
        var store = mock(AuditEventPort.class);
        var event = AuditEvent.of(UUID.randomUUID(), "actor", AuditEvent.Action.PASSWORD_RESET, UUID.randomUUID());
        doThrow(new IllegalStateException()).when(store).append(event);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(TransactionalEventListenerFactory.class);
            context.registerBean(CommittedAuditListener.class, () -> new CommittedAuditListener(store));
            context.refresh();
            var tx = new TransactionTemplate(new DataSourceTransactionManager(
                    new DriverManagerDataSource("jdbc:h2:mem:audit")));
            tx.executeWithoutResult(status -> {
                context.publishEvent(event);
                status.setRollbackOnly();
            });
            tx.executeWithoutResult(status -> {
                context.publishEvent(event);
                verifyNoInteractions(store);
            });
            verify(store).append(event);

            // JDBC has already committed when there is no outer transaction.
            context.publishEvent(event);
            verify(store, times(2)).append(event);
        }
    }
}
