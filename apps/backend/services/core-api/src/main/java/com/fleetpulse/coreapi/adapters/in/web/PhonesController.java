package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.PhonesApi;
import com.fleetpulse.coreapi.application.port.out.SosPhonePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

/** The phones that ring with an SOS (FTW-120). */
@RestController
class PhonesController implements PhonesApi {
    private static final Logger log = LoggerFactory.getLogger(PhonesController.class);

    private final SosPhonePort phones;

    PhonesController(SosPhonePort phones) {
        this.phones = phones;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER')")
    public ResponseEntity<Void> registerPhone(String phoneId) {
        String subject = CurrentUser.subject();
        phones.register(subject, phoneId);
        log.info("Phone registered user={}", subject);
        return ResponseEntity.noContent().build();
    }
}
