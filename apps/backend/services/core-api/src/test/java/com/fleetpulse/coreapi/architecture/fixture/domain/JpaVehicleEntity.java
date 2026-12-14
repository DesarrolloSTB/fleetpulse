package com.fleetpulse.coreapi.architecture.fixture.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * Broken on purpose (test sources only): a domain class that imports JPA.
 * {@code HexagonalRulesCatchViolationsTest} checks that the domain rule rejects it.
 */
@Entity
public class JpaVehicleEntity {
    @Id
    private String id;
}
