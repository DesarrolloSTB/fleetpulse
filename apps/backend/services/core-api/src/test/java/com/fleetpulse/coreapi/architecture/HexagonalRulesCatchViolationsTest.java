package com.fleetpulse.coreapi.architecture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.architecture.fixture.application.SpringUseCase;
import com.fleetpulse.coreapi.architecture.fixture.domain.JpaVehicleEntity;
import com.fleetpulse.coreapi.architecture.fixture.domain.PlainVehicle;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

/**
 * Proves that the rules are not empty promises (FTW-57, criterion 1): they fail on the broken
 * classes of {@code architecture.fixture} and pass on a correct one. The fixtures live only in
 * the test sources, so the production check ({@link HexagonalArchitectureTest}) never sees them.
 */
class HexagonalRulesCatchViolationsTest {

    @Test
    void domainRuleFailsWhenADomainClassImportsJpa() {
        JavaClasses classes = new ClassFileImporter().importClasses(JpaVehicleEntity.class);

        assertThatThrownBy(() -> HexagonalRules.DOMAIN_IS_FRAMEWORK_FREE.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("JpaVehicleEntity")
                .hasMessageContaining("jakarta.persistence.Entity");
    }

    @Test
    void domainRulePassesForAPlainJavaDomainClass() {
        JavaClasses classes = new ClassFileImporter().importClasses(PlainVehicle.class);

        assertThatCode(() -> HexagonalRules.DOMAIN_IS_FRAMEWORK_FREE.check(classes))
                .doesNotThrowAnyException();
    }

    @Test
    void applicationRuleFailsWhenAUseCaseUsesSpring() {
        JavaClasses classes = new ClassFileImporter().importClasses(SpringUseCase.class);

        assertThatThrownBy(() -> HexagonalRules.APPLICATION_IS_FRAMEWORK_FREE.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("org.springframework.stereotype.Service");
    }
}
