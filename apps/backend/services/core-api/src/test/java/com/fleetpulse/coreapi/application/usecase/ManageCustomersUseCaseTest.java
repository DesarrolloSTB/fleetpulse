package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.CustomerPort;
import com.fleetpulse.coreapi.application.usecase.TripRejected.Reason;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.trip.Customer;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageCustomersUseCaseTest {
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID OTHER_ACCOUNT = UUID.randomUUID();

    private final FakeCustomers port = new FakeCustomers();

    @Test
    void adminOnFleetCreatesListsUpdatesAndDeletesCustomers() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE), port);

        Customer created = useCase.create("admin", "Ana", "ana@example.com", "+593991112222");
        assertThat(created.accountId()).isEqualTo(ACCOUNT_ID);
        assertThat(useCase.list("admin")).containsExactly(created);
        assertThat(useCase.update("admin", created.id(), "Ana Perez", null, "+593990000000").name())
                .isEqualTo("Ana Perez");
        useCase.delete("admin", created.id());
        assertThat(useCase.list("admin")).isEmpty();
    }

    @Test
    void personalPlanAndDisallowedRoleAreRejected() {
        var personal = useCase(profile("ACCOUNT_ADMIN", Plan.PERSONAL, AccountStatus.ACTIVE), port);
        assertThatThrownBy(() -> personal.list("admin"))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.PLAN_NOT_ALLOWED));

        var driver = useCase(profile("DRIVER", Plan.FLEET, AccountStatus.ACTIVE), port);
        assertThatThrownBy(() -> driver.list("driver"))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.ROLE_NOT_ALLOWED));
    }

    @Test
    void readOnlyAccountCanListButNotWrite() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.BUSINESS, AccountStatus.READ_ONLY), port);

        assertThat(useCase.list("admin")).isEmpty();
        assertThatThrownBy(() -> useCase.create("admin", "Ana", null, null))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.ACCOUNT_READ_ONLY));
        assertThatThrownBy(() -> useCase.delete("admin", UUID.randomUUID()))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.ACCOUNT_READ_ONLY));
    }

    @Test
    void missingOrOtherAccountCustomerIsNotFound() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE), port);
        Customer other = new Customer(UUID.randomUUID(), OTHER_ACCOUNT, "Other", null, null);
        port.rows.add(other);

        assertThat(useCase.list("admin")).isEmpty();
        assertThatThrownBy(() -> useCase.update("admin", other.id(), "Name", null, null))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.CUSTOMER_NOT_FOUND));
        assertThatThrownBy(() -> useCase.delete("admin", other.id()))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.CUSTOMER_NOT_FOUND));
    }

    @Test
    void duplicateNameFromThePortIsReportedAsNameTaken() {
        port.rejectDuplicateName = true;
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE), port);

        useCase.create("admin", "Ana", null, null);
        assertThatThrownBy(() -> useCase.create("admin", "Ana", null, null))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.CUSTOMER_NAME_TAKEN));
    }

    private static ManageCustomersUseCase useCase(UserProfile profile, CustomerPort customers) {
        return new ManageCustomersUseCase(new TripAccess(subject -> Optional.of(profile)), customers);
    }

    private static UserProfile profile(String role, Plan plan, AccountStatus status) {
        return new UserProfile(UUID.randomUUID(), ACCOUNT_ID, "Admin", role, plan, status, true);
    }

    private static final class FakeCustomers implements CustomerPort {
        final List<Customer> rows = new ArrayList<>();
        boolean rejectDuplicateName;

        @Override
        public List<Customer> findByAccount(UUID accountId) {
            return rows.stream().filter(row -> row.accountId().equals(accountId)).toList();
        }

        @Override
        public Optional<Customer> findById(UUID accountId, UUID customerId) {
            return rows.stream().filter(row -> row.accountId().equals(accountId) && row.id().equals(customerId))
                    .findFirst();
        }

        @Override
        public Customer create(UUID accountId, String name, String email, String phone) {
            if (rejectDuplicateName && rows.stream()
                    .anyMatch(row -> row.accountId().equals(accountId) && row.name().equals(name))) {
                throw new TripRejected(Reason.CUSTOMER_NAME_TAKEN);
            }
            Customer customer = new Customer(UUID.randomUUID(), accountId, name, email, phone);
            rows.add(customer);
            return customer;
        }

        @Override
        public Optional<Customer> update(UUID accountId, UUID customerId, String name, String email, String phone) {
            for (int i = 0; i < rows.size(); i++) {
                Customer row = rows.get(i);
                if (row.accountId().equals(accountId) && row.id().equals(customerId)) {
                    Customer updated = new Customer(customerId, accountId, name, email, phone);
                    rows.set(i, updated);
                    return Optional.of(updated);
                }
            }
            return Optional.empty();
        }

        @Override
        public boolean delete(UUID accountId, UUID customerId) {
            return rows.removeIf(row -> row.accountId().equals(accountId) && row.id().equals(customerId));
        }
    }
}
