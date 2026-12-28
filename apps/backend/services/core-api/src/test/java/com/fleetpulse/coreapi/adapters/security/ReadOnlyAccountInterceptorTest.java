package com.fleetpulse.coreapi.adapters.security;

import com.fleetpulse.websecurity.ApiErrorWriter;
import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

/** FTW-116 criteria 5 and 6: a read-only account cannot write, but reads and SOS go on. */
class ReadOnlyAccountInterceptorTest {

    private final Account readOnly = new Account(UUID.randomUUID(), Plan.FLEET, AccountStatus.READ_ONLY, 10, 0);
    private final ReadOnlyAccountInterceptor interceptor = new ReadOnlyAccountInterceptor(
            new CheckWriteAccessUseCase(subject -> Optional.of(readOnly)),
            new ApiErrorWriter(JsonMapper.builder().build()));

    @BeforeEach
    void logIn() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("admin-a", null));
    }

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void writeOfAReadOnlyAccountGets403() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean passed = interceptor.preHandle(new MockHttpServletRequest("POST", "/api/v1/vehicles"), response, null);

        assertThat(passed).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"code\":\"ACCOUNT_READ_ONLY\"");
    }

    @Test
    void readsAreNeverBlocked() throws Exception {
        assertThat(passes("GET", "/api/v1/vehicles")).isTrue();
    }

    @Test
    void sosAlertsAndSubscriptionStayOpen() throws Exception {
        assertThat(passes("POST", "/api/v1/vehicles/" + UUID.randomUUID() + "/sos")).isTrue();
        assertThat(passes("POST", "/api/v1/sos/" + UUID.randomUUID() + "/attend")).isTrue();
        assertThat(passes("PATCH", "/api/v1/alerts/" + UUID.randomUUID())).isTrue();
        assertThat(passes("PUT", "/api/v1/account/subscription")).isTrue();
        assertThat(passes("PUT", "/api/v1/me/phones/cAbCdEfGhIjKlMnOpQrStU")).isTrue();
        assertThat(passes("POST", "/api/v1/webhooks/payments")).isTrue();
        assertThat(passes("POST", "/api/v1/webhooks/other")).isFalse();
    }

    private boolean passes(String method, String path) throws Exception {
        return interceptor.preHandle(new MockHttpServletRequest(method, path), new MockHttpServletResponse(), null);
    }
}
