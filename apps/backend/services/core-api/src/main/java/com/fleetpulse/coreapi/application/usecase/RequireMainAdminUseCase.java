package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.MainAdminPort;

/**
 * Reusable guard for endpoints restricted to the main account admin (such as subscription and
 * payments in FTW-77).
 */
public class RequireMainAdminUseCase {
    private final MainAdminPort mainAdmins;

    public RequireMainAdminUseCase(MainAdminPort mainAdmins) {
        this.mainAdmins = mainAdmins;
    }

    public void require(String subject) {
        if (!mainAdmins.isMainAdmin(subject)) {
            throw new MainAdminRequiredException();
        }
    }
}
