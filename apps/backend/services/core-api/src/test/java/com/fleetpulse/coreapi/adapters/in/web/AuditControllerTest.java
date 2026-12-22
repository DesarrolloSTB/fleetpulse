package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.AuditEventPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AuditControllerTest {
    private final UserProfilePort profiles = mock();
    private final AuditEventPort store = mock();
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuditController(profiles, store)).build();

    @BeforeEach
    void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("actor", null));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void usesTheAccountFromTheProfile() throws Exception {
        var profile = new UserProfile(UUID.randomUUID(), UUID.randomUUID(), "Admin", "ACCOUNT_ADMIN",
                Plan.FLEET, AccountStatus.ACTIVE, false);
        when(profiles.findBySubject("actor")).thenReturn(Optional.of(profile));
        var event = AuditEvent.of(profile.accountId(), "actor", AuditEvent.Action.USER_CREATED, UUID.randomUUID());
        when(store.listByAccount(profile.accountId())).thenReturn(List.of(event));

        mvc.perform(get("/api/v1/audit-events").param("accountId", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventId").value(event.eventId().toString()))
                .andExpect(jsonPath("$[0].accountId").value(profile.accountId().toString()));
        verify(store).listByAccount(profile.accountId());
    }

    @Test
    void missingAccountCannotReadEvents() throws Exception {
        mvc.perform(get("/api/v1/audit-events"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUDIT_FORBIDDEN"));
        verifyNoInteractions(store);
    }
}
