package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.UserDirectoryPort;
import com.fleetpulse.coreapi.application.usecase.UserManagementRejected;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.UserIdentity;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcUserDirectoryAdapter implements UserDirectoryPort {
    private final JdbcClient jdbc;
    private final ShareLinkPort shareLinks;

    JdbcUserDirectoryAdapter(JdbcClient jdbc) {
        this(jdbc, new JdbcShareLinkAdapter(jdbc));
    }

    @Autowired
    public JdbcUserDirectoryAdapter(JdbcClient jdbc, ShareLinkPort shareLinks) {
        this.jdbc = jdbc;
        this.shareLinks = shareLinks;
    }

    private static final String USERS = """
            SELECT p.id, p.keycloak_id, p.name, p.email, p.role, p.phone, p.is_main_admin,
                   p.can_stop_engine, %s,
                   ARRAY(SELECT v.id FROM vehicle v WHERE v.account_id = p.account_id AND v.state = 'ACTIVE'
                         AND ((p.role = 'DRIVER' AND v.driver_id = p.id)
                           OR (p.role = 'VEHICLE_OWNER' AND v.id IN (SELECT vehicle_id FROM vehicle_owner WHERE user_id = p.id)))
                         ORDER BY v.id) AS vehicles
            FROM user_profile p
            WHERE p.account_id = :account
            """.formatted(PermissionColumns.SELECT);

    private UserIdentity entry(ResultSet row, int index) throws SQLException {
        Object[] rawVehicles = (Object[]) row.getArray("vehicles").getArray();
        List<UUID> vehicles = Arrays.stream(rawVehicles).map(UUID.class::cast).toList();
        ManagedUser user = new ManagedUser(row.getObject("id", UUID.class), row.getString("name"),
                row.getString("email"), ManagedRole.valueOf(row.getString("role")),
                row.getString("phone"), row.getBoolean("is_main_admin"),
                row.getBoolean("can_stop_engine"), PermissionColumns.read(row), vehicles);
        return new UserIdentity(user, row.getString("keycloak_id"));
    }

    @Override
    public List<ManagedUser> list(UUID accountId) {
        return jdbc.sql(USERS + " ORDER BY p.name, p.id").param("account", accountId)
                .query(this::entry).list().stream().map(UserIdentity::user).toList();
    }

    @Override
    public Optional<UserIdentity> find(UUID accountId, UUID userId) {
        return jdbc.sql(USERS + " AND p.id = :id").param("account", accountId).param("id", userId)
                .query(this::entry).optional();
    }

    @Override
    @Transactional
    public <T> T withLockedUser(UUID accountId, UUID userId, Function<UserIdentity, T> mutation) {
        UserIdentity user = jdbc.sql(USERS + " AND p.id = :id FOR UPDATE OF p")
                .param("account", accountId).param("id", userId).query(this::entry).optional()
                .orElseThrow(() -> new UserManagementRejected(UserManagementRejected.Reason.USER_NOT_FOUND));
        return mutation.apply(user);
    }

    @Override
    @Transactional
    public ManagedUser update(UUID accountId, UUID userId, NewUser user) {
        try {
            jdbc.sql("""
                    UPDATE user_profile
                    SET name = :name, email = :email, phone = :phone,
                        can_stop_engine = :stopEngine, can_share_links = :sharePrivate,
                        can_share_customer = :shareCustomer, can_add_trips = :changeTrips, also_drives = :alsoDrives
                    WHERE id = :id AND account_id = :account AND role = :role
                    """).param("name", user.name()).param("email", user.email()).param("phone", user.phone())
                    .param("stopEngine", user.canStopEngine()).params(PermissionColumns.params(user.permissions()))
                    .param("id", userId).param("account", accountId).param("role", user.role().name()).update();
        } catch (DuplicateKeyException takenEmail) {
            throw new UserManagementRejected(UserManagementRejected.Reason.EMAIL_TAKEN);
        }
        boolean isMainAdmin = Boolean.TRUE.equals(jdbc.sql(
                "SELECT is_main_admin FROM user_profile WHERE id = :id AND account_id = :account")
                .param("id", userId).param("account", accountId).query(Boolean.class).optional().orElse(false));
        if (user.role() == ManagedRole.ACCOUNT_ADMIN) {
            return new ManagedUser(userId, user.name(), user.email(), user.role(), user.phone(),
                    isMainAdmin, user.canStopEngine(), user.permissions(), List.of());
        }
        // Clearing a retained assignment would revoke its phone credential.
        boolean isDriver = user.role() == ManagedRole.DRIVER;
        String unassign = isDriver ? "UPDATE vehicle SET driver_id = NULL WHERE driver_id = :id" : "DELETE FROM vehicle_owner WHERE user_id = :id";
        String others = user.vehicleIds().isEmpty() ? "" : " AND " + (isDriver ? "id" : "vehicle_id") + " NOT IN (:retained)";
        jdbc.sql(unassign + others).param("id", userId).param("retained", user.vehicleIds()).update();
        assignVehicles(userId, accountId, user.role(), user.vehicleIds());
        shareLinks.revokeIneligibleVehicleLinks(accountId);
        if (user.role() == ManagedRole.VEHICLE_OWNER && !user.permissions().alsoDrives()) unlinkPhones(userId);
        return new ManagedUser(userId, user.name(), user.email(), user.role(), user.phone(),
                isMainAdmin, user.canStopEngine(), user.permissions(), user.vehicleIds());
    }

    @Override
    @Transactional
    public void delete(UUID accountId, UUID userId) {
        shareLinks.revokeByCreatorBeforeDelete(accountId, userId);
        try {
            jdbc.sql("DELETE FROM user_profile WHERE account_id = :account AND id = :id")
                    .param("account", accountId).param("id", userId).update();
        } catch (DataIntegrityViolationException ex) {
            throw new UserManagementRejected(UserManagementRejected.Reason.USER_IN_USE);
        }
    }

    /** The phone of an owner who does not drive any more stops being a GPS. The GPS of the vehicle stays. */
    private void unlinkPhones(UUID userId) {
        jdbc.sql("UPDATE phone_tracker_link SET token_digest = NULL WHERE linked_by = :id").param("id", userId).update();
    }

    @Override
    public boolean emailExists(String email) {
        return jdbc.sql("SELECT COUNT(*) FROM user_profile WHERE email = :email")
                .param("email", email).query(Integer.class).single() > 0;
    }

    @Override
    public boolean vehiclesBelongTo(List<UUID> vehicleIds, UUID accountId) {
        if (vehicleIds.isEmpty()) {
            return true;
        }
        int found = jdbc.sql("SELECT COUNT(*) FROM vehicle WHERE account_id = :accountId AND state = 'ACTIVE' AND id IN (:ids)")
                .param("accountId", accountId).param("ids", vehicleIds).query(Integer.class).single();
        return found == new HashSet<>(vehicleIds).size();
    }

    @Override
    @Transactional
    public ManagedUser save(UUID accountId, String keycloakId, NewUser user) {
        UUID id = UUID.randomUUID();
        int inserted = jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email, phone,
                                          is_main_admin, can_stop_engine, can_share_links, can_share_customer, can_add_trips, also_drives)
                VALUES (:id, :accountId, :keycloakId, :role, :name, :email, :phone, FALSE, :canStopEngine,
                        :sharePrivate, :shareCustomer, :changeTrips, :alsoDrives)
                ON CONFLICT (email) DO NOTHING
                """)
                .param("id", id).param("accountId", accountId).param("keycloakId", keycloakId)
                .param("role", user.role().name()).param("name", user.name()).param("email", user.email())
                .param("phone", user.phone())
                .param("canStopEngine", user.canStopEngine()).params(PermissionColumns.params(user.permissions()))
                .update();
        if (inserted == 0) {
            throw new UserManagementRejected(UserManagementRejected.Reason.EMAIL_TAKEN);
        }
        List<UUID> vehicles = user.role() == ManagedRole.ACCOUNT_ADMIN ? List.of() : user.vehicleIds();
        assignVehicles(id, accountId, user.role(), vehicles);
        if (!vehicles.isEmpty()) {
            shareLinks.revokeIneligibleVehicleLinks(accountId);
        }
        return new ManagedUser(id, user.name(), user.email(), user.role(), user.phone(),
                false, user.canStopEngine(), user.permissions(), vehicles);
    }

    /** A driver goes to {@code vehicle.driver_id}. An owner joins the other owners of the vehicle (FTW-369). */
    private void assignVehicles(UUID userId, UUID accountId, ManagedRole role, List<UUID> vehicleIds) {
        if (vehicleIds.isEmpty()) {
            return;
        }
        String vehicles = " WHERE account_id = :accountId AND state = 'ACTIVE' AND id IN (:ids)";
        // DO UPDATE and not DO NOTHING: the vehicles that the owner already has count too.
        int assigned = jdbc.sql(role == ManagedRole.DRIVER
                ? "UPDATE vehicle SET driver_id = :userId" + vehicles
                : "INSERT INTO vehicle_owner (vehicle_id, user_id) SELECT id, :userId FROM vehicle" + vehicles
                        + " ON CONFLICT (vehicle_id, user_id) DO UPDATE SET user_id = EXCLUDED.user_id")
                .param("userId", userId).param("accountId", accountId).param("ids", vehicleIds)
                .update();
        if (assigned != new HashSet<>(vehicleIds).size()) {
            throw new UserManagementRejected(UserManagementRejected.Reason.UNKNOWN_VEHICLE);
        }
    }
}
