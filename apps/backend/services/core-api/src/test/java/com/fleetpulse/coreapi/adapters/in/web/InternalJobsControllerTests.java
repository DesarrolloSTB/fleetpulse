package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.adapters.in.scheduler.PendingAccountCleanupJob;
import com.fleetpulse.coreapi.application.usecase.PurgePendingAccountsUseCase;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:internal-jobs-test")
@AutoConfigureMockMvc
class InternalJobsControllerTests {

    private static final String URL = "/api/internal/jobs/pending-account-cleanup";

    @Autowired
    private MockMvc mvc;
    @MockitoBean(name = "redisChannels")
    private org.springframework.data.redis.listener.RedisMessageListenerContainer redis;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private PurgePendingAccountsUseCase purgePendingAccounts;

    @Test
    void returns401WithoutToken() throws Exception {
        mvc.perform(post(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(purgePendingAccounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACCOUNT_ADMIN", "VEHICLE_OWNER", "DRIVER"})
    void returns403ForUserRoles(String role) throws Exception {
        stubRole(role);
        mvc.perform(post(URL).header("Authorization", "Bearer tok-" + role))
                .andExpect(status().isForbidden());
        verifyNoInteractions(purgePendingAccounts);
    }

    @Test
    void returns204WithSchedulerRoleAndRunsUseCaseOnce() throws Exception {
        stubRole("SCHEDULER");
        when(purgePendingAccounts.purgeOlderThan(Duration.ofDays(7))).thenReturn(2);

        mvc.perform(post(URL).header("Authorization", "Bearer tok-SCHEDULER"))
                .andExpect(status().isNoContent());

        verify(purgePendingAccounts, times(1)).purgeOlderThan(Duration.ofDays(7));
    }

    @Test
    void schedulerTokenCannotAccessUserEndpoints() throws Exception {
        stubRole("SCHEDULER");
        mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer tok-SCHEDULER"))
                .andExpect(status().isForbidden());
    }

    @Test
    void pendingAccountCleanupJobKeepsScheduledAnnotation() throws NoSuchMethodException {
        Method method = PendingAccountCleanupJob.class.getDeclaredMethod("purgeExpiredPendingAccounts");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);
        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).isEqualTo("${fleetpulse.signup.cleanup-cron:0 0 3 * * *}");
    }

    private void stubRole(String role) {
        when(decoder.decode("tok-" + role)).thenReturn(Jwt.withTokenValue("tok-" + role)
                .subject("sub-" + role)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .header("alg", "RS256")
                .build());
    }
}
