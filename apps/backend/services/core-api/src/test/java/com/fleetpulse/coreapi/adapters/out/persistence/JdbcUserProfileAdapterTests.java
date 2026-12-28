package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.Permissions;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class JdbcUserProfileAdapterTests {
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    private EmbeddedDatabase database;
    private JdbcUserProfileAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        jdbc.sql("CREATE TABLE account (id UUID, plan VARCHAR, status VARCHAR, name VARCHAR)").update();
        jdbc.sql("""
                CREATE TABLE user_profile (id UUID, account_id UUID, keycloak_id VARCHAR,
                                           role VARCHAR, name VARCHAR, can_share_links BOOLEAN,
                                           can_add_trips BOOLEAN, can_share_customer BOOLEAN DEFAULT FALSE,
                                           also_drives BOOLEAN DEFAULT FALSE)
                """).update();
        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', 'Transportes Andinos')").param(ACCOUNT_ID).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'driver-a', 'DRIVER', 'Ana', FALSE, FALSE, TRUE, FALSE)")
                .param(USER_ID).param(ACCOUNT_ID).update();
        adapter = new JdbcUserProfileAdapter(jdbc);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void findsProfileWithAccountPlanStatusAndCanShareLinks() {
        assertThat(adapter.findBySubject("driver-a"))
                .contains(new UserProfile(USER_ID, ACCOUNT_ID, "Ana", "DRIVER",
                        Plan.FLEET, AccountStatus.ACTIVE, new Permissions(false, true, false, false), "Transportes Andinos"));
    }

    @Test
    void unknownSubjectReturnsEmpty() {
        assertThat(adapter.findBySubject("unknown")).isEmpty();
    }
}
