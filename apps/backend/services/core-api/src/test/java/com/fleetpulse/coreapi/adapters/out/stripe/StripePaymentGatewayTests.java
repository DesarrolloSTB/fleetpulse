package com.fleetpulse.coreapi.adapters.out.stripe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FTW-77: the Stripe adapter refuses live mode and never calls Stripe without a test key. */
class StripePaymentGatewayTests {

    @Test
    void rejectsLiveModeOrLiveKeys() {
        assertThatThrownBy(() -> new StripePaymentGateway(properties("live", "", "")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test mode");
        assertThatThrownBy(() -> new StripePaymentGateway(properties("test", "sk_live_123", "")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test keys");
        assertThat(new StripePaymentGateway(properties("test", "sk_test_123", "whsec_1"))).isNotNull();
    }

    @Test
    void withoutAKeyCheckoutFailsBeforeAnyStripeCall() {
        StripePaymentGateway gateway = new StripePaymentGateway(properties("test", "", ""));
        CheckoutRequest request = new CheckoutRequest(UUID.randomUUID(), null, "a@b.c",
                Plan.FLEET, 0, 10, new BigDecimal("1010"), true);

        assertThatThrownBy(() -> gateway.createCheckout(request))
                .isInstanceOf(PaymentGatewayException.class)
                .hasMessageContaining("STRIPE_SECRET_KEY");
    }

    private static StripeProperties properties(String mode, String key, String webhookSecret) {
        return new StripeProperties(mode, key, webhookSecret, null, null, null);
    }
}
