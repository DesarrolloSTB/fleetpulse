package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.domain.user.NewUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class JdbcUserDirectoryCanShareLinksTests {
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    private EmbeddedDatabase database;
    private JdbcUserDirectoryAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        jdbc.sql("""
                CREATE TABLE user_profile (id UUID, account_id UUID, keycloak_id VARCHAR,
                                           role VARCHAR, name VARCHAR, email VARCHAR, phone VARCHAR,
                                           is_main_admin BOOLEAN, can_stop_engine BOOLEAN, can_share_links BOOLEAN,
                                           can_add_trips BOOLEAN, can_share_customer BOOLEAN DEFAULT FALSE,
                                           also_drives BOOLEAN DEFAULT FALSE)
                """).update();
        jdbc.sql("""
                CREATE TABLE vehicle (id UUID, account_id UUID, driver_id UUID,
                                      state VARCHAR DEFAULT 'ACTIVE')
                """).update();
        jdbc.sql("CREATE TABLE vehicle_owner (vehicle_id UUID, user_id UUID, PRIMARY KEY (vehicle_id, user_id))").update();
        jdbc.sql("""
                CREATE TABLE share_link (id UUID, token VARCHAR, kind VARCHAR, trip_id UUID, vehicle_id UUID,
                                         created_by UUID, expires_at TIMESTAMP WITH TIME ZONE, revoked BOOLEAN)
                """).update();
        jdbc.sql("""
                INSERT INTO user_profile VALUES (?, ?, 'driver-sub', 'DRIVER', 'Ana', 'ana@example.com', '+593990001111', FALSE, FALSE, TRUE, FALSE, FALSE, FALSE)
                """).params(USER_ID, ACCOUNT_ID).update();
        adapter = new JdbcUserDirectoryAdapter(jdbc);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void readsAndUpdatesCanShareLinks() {
        assertThat(adapter.find(ACCOUNT_ID, USER_ID))
                .get()
                .extracting(u -> u.user().permissions().sharePrivate())
                .isEqualTo(true);

        ManagedUser updated = adapter.update(ACCOUNT_ID, USER_ID,
                new NewUser("Ana", "ana@example.com", ManagedRole.DRIVER, "+593990001111", false, false, List.of()));

        assertThat(updated.permissions().sharePrivate()).isFalse();
        assertThat(adapter.find(ACCOUNT_ID, USER_ID))
                .get()
                .extracting(u -> u.user().permissions().sharePrivate())
                .isEqualTo(false);
    }
}
