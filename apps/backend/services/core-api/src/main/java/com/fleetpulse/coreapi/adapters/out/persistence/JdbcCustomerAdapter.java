package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.CustomerPort;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.Customer;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCustomerAdapter implements CustomerPort {
    private static final String SELECT = """
            SELECT id, account_id, name, email, phone
            FROM customer
            """;

    private final JdbcClient jdbc;

    public JdbcCustomerAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Customer> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + " WHERE account_id = :accountId ORDER BY name, id")
                .param("accountId", accountId)
                .query(this::map)
                .list();
    }

    @Override
    public Optional<Customer> findById(UUID accountId, UUID customerId) {
        return jdbc.sql(SELECT + " WHERE account_id = :accountId AND id = :customerId")
                .param("accountId", accountId)
                .param("customerId", customerId)
                .query(this::map)
                .optional();
    }

    @Override
    public Customer create(UUID accountId, String name, @Nullable String email, @Nullable String phone) {
        UUID id = UUID.randomUUID();
        try {
            jdbc.sql("""
                    INSERT INTO customer (id, account_id, name, email, phone)
                    VALUES (:id, :accountId, :name, :email, :phone)
                    """)
                    .param("id", id)
                    .param("accountId", accountId)
                    .param("name", name)
                    .param("email", email)
                    .param("phone", phone)
                    .update();
        } catch (DuplicateKeyException taken) {
            throw new TripRejected(TripRejected.Reason.CUSTOMER_NAME_TAKEN);
        }
        return new Customer(id, accountId, name, email, phone);
    }

    @Override
    public Optional<Customer> update(UUID accountId, UUID customerId, String name,
                                     @Nullable String email, @Nullable String phone) {
        int updated;
        try {
            updated = jdbc.sql("""
                    UPDATE customer
                    SET name = :name, email = :email, phone = :phone
                    WHERE id = :customerId AND account_id = :accountId
                    """)
                    .param("name", name)
                    .param("email", email)
                    .param("phone", phone)
                    .param("customerId", customerId)
                    .param("accountId", accountId)
                    .update();
        } catch (DuplicateKeyException taken) {
            throw new TripRejected(TripRejected.Reason.CUSTOMER_NAME_TAKEN);
        }
        return updated == 0 ? Optional.empty()
                : Optional.of(new Customer(customerId, accountId, name, email, phone));
    }

    @Override
    public boolean delete(UUID accountId, UUID customerId) {
        try {
            return jdbc.sql("DELETE FROM customer WHERE id = :customerId AND account_id = :accountId")
                    .param("customerId", customerId)
                    .param("accountId", accountId)
                    .update() > 0;
        } catch (DataIntegrityViolationException hasTrips) {
            throw new TripRejected(TripRejected.Reason.CUSTOMER_HAS_TRIPS);
        }
    }

    private Customer map(ResultSet row, int index) throws SQLException {
        return new Customer(
                row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class),
                row.getString("name"),
                row.getString("email"),
                row.getString("phone"));
    }
}
