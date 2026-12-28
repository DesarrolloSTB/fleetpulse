package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.adapters.in.web.api.model.Role;
import com.fleetpulse.coreapi.adapters.in.web.api.model.UserInput;
import com.fleetpulse.coreapi.domain.user.Permissions;
import org.junit.jupiter.api.Test;

/** The permissions of a new user when the request does not say them (FTW-345). */
class UserMapperTest {

    @Test
    void aDriverSharesTheTwoLinks() {
        assertThat(permissions(input(Role.DRIVER))).isEqualTo(new Permissions(true, true, false, false));
    }

    @Test
    void anOwnerSharesOnlyThePrivateLinkAndDoesNotDrive() {
        assertThat(permissions(input(Role.VEHICLE_OWNER))).isEqualTo(new Permissions(true, false, false, false));
    }

    @Test
    void theAdminDecidesEachOne() {
        var owner = input(Role.VEHICLE_OWNER).canShareLinks(false).canShareCustomer(true).alsoDrives(true);
        assertThat(permissions(owner)).isEqualTo(new Permissions(false, true, false, true));
    }

    private static UserInput input(Role role) {
        return new UserInput("Ana", "ana@example.com", role);
    }

    private static Permissions permissions(UserInput input) {
        return UserMapper.toNewUser(input).permissions();
    }
}
