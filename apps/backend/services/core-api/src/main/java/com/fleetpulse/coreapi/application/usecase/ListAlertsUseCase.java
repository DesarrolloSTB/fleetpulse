package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.domain.alert.Alert;
import java.util.List;
import java.util.Optional;

public class ListAlertsUseCase {
    private final AccountPort accounts;
    private final AlertPort alerts;

    public ListAlertsUseCase(AccountPort accounts, AlertPort alerts) {
        this.accounts = accounts;
        this.alerts = alerts;
    }

    /** Empty when the user has no account. */
    public Optional<List<Alert>> list(String subject, boolean onlyActive) {
        return accounts.findBySubject(subject).map(account -> alerts.findVisible(subject, onlyActive));
    }
}
