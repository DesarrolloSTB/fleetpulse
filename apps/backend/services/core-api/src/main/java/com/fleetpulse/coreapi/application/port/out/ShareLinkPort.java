package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import java.util.Optional;

public interface ShareLinkPort {
    Optional<ShareLink> findByToken(String token);
}
