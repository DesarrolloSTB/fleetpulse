package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.application.usecase.LinkVehiclePhoneUseCase;
import com.fleetpulse.coreapi.application.usecase.RegisterVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-116: concurrent vehicle registrations serialize on the account lock and respect limits. */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class VehicleRegistrationConcurrencyPostgresTests {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Autowired
    private RegisterVehicleUseCase registerVehicle;
    @Autowired
    private LinkVehiclePhoneUseCase phones;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;

    private VehicleFixtures f;

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM payment").update();
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();
        f = VehicleFixtures.seed(jdbc);
        // VehicleFixtures seeds 3 vehicles on accountA; allow 4 total so exactly 1 slot is free.
        jdbc.sql("UPDATE account SET plan = 'FLEET', phone_vehicles = 4, gps_vehicles = 0 WHERE id = ?")
                .param(f.accountA).update();
    }

    @Test
    void twoConcurrentRegistrationsWithOneFreeSlotAllowOnlyOne() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Object>> tasks = List.of(
                registerTask("PAA-0001", ready, start),
                registerTask("PAA-0002", ready, start));

        List<Object> results = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> futures = tasks.stream().map(pool::submit).toList();
            ready.await();
            start.countDown();
            for (Future<Object> future : futures) {
                results.add(future.get());
            }
        }

        assertThat(results.stream().filter(VehicleSummary.class::isInstance).count()).isEqualTo(1);
        assertThat(results.stream()
                .filter(VehicleRegistrationRejected.class::isInstance)
                .map(VehicleRegistrationRejected.class::cast)
                .map(VehicleRegistrationRejected::reason))
                .containsExactly(VehicleRegistrationRejected.Reason.PLAN_LIMIT_REACHED);
        assertThat(jdbc.sql("SELECT count(*) FROM vehicle WHERE account_id = ?")
                .param(f.accountA).query(Long.class).single()).isEqualTo(4);
    }

    /** The driver and the owner press the button at the same time: the last one stays, and nobody gets an error (FTW-344). */
    @Test
    void phonesThatLinkAtTheSameTimeLeaveOneLink() throws Exception {
        jdbc.sql("UPDATE user_profile SET also_drives = TRUE WHERE role = 'VEHICLE_OWNER'").update();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> links = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(6)) {
            for (int i = 0; i < 6; i++) {
                String user = i % 2 == 0 ? "driver-a" : "owner-a";
                links.add(pool.submit(() -> {
                    start.await();
                    return phones.link(user, f.vehicleA1).orElseThrow().deviceId();
                }));
            }
            start.countDown();
        }

        List<String> devices = new ArrayList<>();
        for (Future<String> link : links) devices.add(link.get());
        String linked = jdbc.sql("""
                SELECT d.imei FROM gps_device d JOIN phone_tracker_link l ON l.device_id = d.id
                WHERE d.vehicle_id = ? AND l.token_digest IS NOT NULL
                """).param(f.vehicleA1).query(String.class).single();
        assertThat(devices).doesNotHaveDuplicates().contains(linked);
    }

    private Callable<Object> registerTask(String plate, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            start.await();
            try {
                return registerVehicle.register("admin-a", new NewVehicle(
                        plate, VehicleType.CAR, "Sedan", null, List.of(), null, "PHONE"));
            } catch (VehicleRegistrationRejected rejected) {
                return rejected;
            }
        };
    }
}
