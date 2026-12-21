package com.fleetpulse.coreapi.adapters.out.stripe;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Stripe test-mode settings (FTW-77). Never contains a live key. */
@ConfigurationProperties("fleetpulse.stripe")
record StripeProperties(
        String mode,
        String secretKey,
        String webhookSecret,
        String successUrl,
        String cancelUrl,
        String portalReturnUrl) {

    StripeProperties {
        if (mode == null || mode.isBlank()) {
            mode = "test";
        }
        if (successUrl == null || successUrl.isBlank()) {
            successUrl = "http://localhost:5173/app/account/subscription?checkout=success";
        }
        if (cancelUrl == null || cancelUrl.isBlank()) {
            cancelUrl = "http://localhost:5173/app/account/subscription?checkout=cancel";
        }
        if (portalReturnUrl == null || portalReturnUrl.isBlank()) {
            portalReturnUrl = "http://localhost:5173/app/account/subscription";
        }
    }
}
