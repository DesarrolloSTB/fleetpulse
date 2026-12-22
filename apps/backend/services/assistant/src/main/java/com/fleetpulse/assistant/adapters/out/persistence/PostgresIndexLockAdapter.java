package com.fleetpulse.assistant.adapters.out.persistence;

import com.fleetpulse.assistant.application.port.out.IndexLockPort;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;

@Component
public class PostgresIndexLockAdapter implements IndexLockPort {
    private static final long LOCK_ID = 8_080_080L;
    private final DataSource dataSource;

    public PostgresIndexLockAdapter(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void runIfAvailable(Runnable action) {
        try (Connection connection = dataSource.getConnection()) {
            if (!lock(connection, "SELECT pg_try_advisory_lock(?)")) {
                return;
            }
            try {
                action.run();
            } finally {
                lock(connection, "SELECT pg_advisory_unlock(?)");
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Knowledge index lock failed", exception);
        }
    }

    private static boolean lock(Connection connection, String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, LOCK_ID);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getBoolean(1);
            }
        }
    }
}
