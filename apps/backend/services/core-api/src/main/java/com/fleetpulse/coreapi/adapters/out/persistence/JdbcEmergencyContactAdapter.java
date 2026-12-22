package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.EmergencyContactPort;
import com.fleetpulse.coreapi.domain.sos.EmergencyContact;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcEmergencyContactAdapter implements EmergencyContactPort {
    private final JdbcClient jdbc;

    public JdbcEmergencyContactAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<EmergencyContact> findByAccountId(UUID accountId) {
        return jdbc.sql("SELECT name, phone, email FROM emergency_contact WHERE account_id = :accountId")
                .param("accountId", accountId)
                .query((row, n) -> new EmergencyContact(
                        row.getString("name"),
                        row.getString("phone"),
                        row.getString("email")))
                .optional();
    }

    @Override
    public EmergencyContact save(UUID accountId, EmergencyContact contact) {
        jdbc.sql("""
                INSERT INTO emergency_contact (account_id, name, phone, email, updated_at)
                VALUES (:accountId, :name, :phone, :email, NOW())
                ON CONFLICT (account_id) DO UPDATE
                SET name = :name, phone = :phone, email = :email, updated_at = NOW()
                """)
                .param("accountId", accountId)
                .param("name", contact.name())
                .param("phone", contact.phone())
                .param("email", contact.email())
                .update();
        return contact;
    }
}
