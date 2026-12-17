package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class JdbcChannelAccessAdapterTests {
    private static final UUID ACCOUNT_A = UUID.randomUUID();
    private static final UUID ACCOUNT_B = UUID.randomUUID();

    private EmbeddedDatabase database;
    private JdbcChannelAccessAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        jdbc.sql("CREATE TABLE user_profile (account_id UUID, keycloak_id VARCHAR, role VARCHAR)").update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, 'admin-a', 'ACCOUNT_ADMIN')").param(ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, 'driver-a', 'DRIVER')").param(ACCOUNT_A).update();
        adapter = new JdbcChannelAccessAdapter(jdbc);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void adminOfTheAccountIsAccepted() {
        assertThat(adapter.isAccountAdmin("admin-a", ACCOUNT_A)).isTrue();
    }

    @Test
    void adminOfAnotherAccountDriverAndUnknownUserAreRejected() {
        assertThat(adapter.isAccountAdmin("admin-a", ACCOUNT_B)).isFalse();
        assertThat(adapter.isAccountAdmin("driver-a", ACCOUNT_A)).isFalse();
        assertThat(adapter.isAccountAdmin("unknown", ACCOUNT_A)).isFalse();
    }
}
