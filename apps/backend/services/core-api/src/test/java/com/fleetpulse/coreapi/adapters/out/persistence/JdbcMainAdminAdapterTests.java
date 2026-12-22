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

class JdbcMainAdminAdapterTests {
    private EmbeddedDatabase database;
    private JdbcMainAdminAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        jdbc.sql("CREATE TABLE user_profile (id UUID, keycloak_id VARCHAR, role VARCHAR, is_main_admin BOOLEAN)")
                .update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, 'main-sub', 'ACCOUNT_ADMIN', TRUE)")
                .param(UUID.randomUUID()).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, 'second-sub', 'ACCOUNT_ADMIN', FALSE)")
                .param(UUID.randomUUID()).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, 'driver-sub', 'DRIVER', TRUE)")
                .param(UUID.randomUUID()).update();
        adapter = new JdbcMainAdminAdapter(jdbc);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void returnsTrueOnlyForMainAccountAdmin() {
        assertThat(adapter.isMainAdmin("main-sub")).isTrue();
        assertThat(adapter.isMainAdmin("second-sub")).isFalse();
        assertThat(adapter.isMainAdmin("driver-sub")).isFalse();
        assertThat(adapter.isMainAdmin("unknown")).isFalse();
    }
}
