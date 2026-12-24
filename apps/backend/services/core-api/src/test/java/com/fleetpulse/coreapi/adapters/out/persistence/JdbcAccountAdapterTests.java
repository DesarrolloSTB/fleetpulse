package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class JdbcAccountAdapterTests {
    private static final UUID ACCOUNT = UUID.randomUUID();

    private EmbeddedDatabase database;
    private JdbcAccountAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        jdbc.sql("CREATE TABLE account (id UUID, plan VARCHAR, status VARCHAR, phone_vehicles INT, gps_vehicles INT)")
                .update();
        jdbc.sql("CREATE TABLE user_profile (account_id UUID, keycloak_id VARCHAR)").update();
        jdbc.sql("INSERT INTO account VALUES (?, 'PERSONAL', 'READ_ONLY', 1, 2)").param(ACCOUNT).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, 'admin-a')").param(ACCOUNT).update();
        adapter = new JdbcAccountAdapter(jdbc);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void findsTheAccountOfTheUserWithPlanAndStatus() {
        assertThat(adapter.findBySubject("admin-a"))
                .contains(new Account(ACCOUNT, Plan.PERSONAL, AccountStatus.READ_ONLY, 1, 2));
    }

    @Test
    void unknownUserHasNoAccount() {
        assertThat(adapter.findBySubject("unknown")).isEmpty();
    }
}
