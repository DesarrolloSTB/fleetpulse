package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.model.Role;
import com.fleetpulse.coreapi.adapters.in.web.api.model.User;
import com.fleetpulse.coreapi.adapters.in.web.api.model.UserInput;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.Permissions;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Maps managed users to the generated contract models and back. */
final class UserMapper {

    private UserMapper() {
    }

    /** {@code temporaryPassword} only when it was just set. */
    static User toUser(ManagedUser user, @Nullable String temporaryPassword) {
        Permissions can = user.permissions();
        return new User(user.name(), user.email(), Role.fromValue(user.role().name()))
                .id(user.id())
                .phone(user.phone())
                .isMainAdmin(user.isMainAdmin())
                .canStopEngine(user.canStopEngine())
                .canShareLinks(can.sharePrivate())
                .canShareCustomer(can.shareCustomer())
                .canAddTrips(can.changeTrips())
                .alsoDrives(can.alsoDrives())
                .vehicleIds(user.vehicleIds())
                .temporaryPassword(temporaryPassword);
    }

    static NewUser toNewUser(UserInput input) {
        String role = input.getRole().getValue();
        ManagedRole managedRole = ManagedRole.from(role).orElseThrow(() -> new RoleNotAllowed(role));
        List<UUID> vehicleIds = input.getVehicleIds() == null ? List.of() : input.getVehicleIds();
        // A driver gives the link to the customer; the customer of an owner is usually the one of the company (FTW-345).
        boolean shareCustomer = input.getCanShareCustomer() == null
                ? managedRole == ManagedRole.DRIVER : input.getCanShareCustomer();
        var permissions = new Permissions(!Boolean.FALSE.equals(input.getCanShareLinks()), shareCustomer,
                Boolean.TRUE.equals(input.getCanAddTrips()), Boolean.TRUE.equals(input.getAlsoDrives()));
        String phone = input.getPhone() == null ? null : input.getPhone().trim();
        return new NewUser(input.getName(), input.getEmail(), managedRole, phone,
                Boolean.TRUE.equals(input.getCanStopEngine()), permissions, vehicleIds);
    }

    /** A role the admin may not give, such as ACCOUNT_ADMIN. */
    static class RoleNotAllowed extends RuntimeException {
        RoleNotAllowed(String role) {
            super(role);
        }
    }
}
