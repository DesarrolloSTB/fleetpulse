package com.fleetpulse.coreapi.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Checks the production classes of core-api against the hexagonal rules (FTW-57).
 * It runs with {@code ./gradlew build}, so CI fails for QA and PROD when a rule is broken.
 */
@AnalyzeClasses(packages = "com.fleetpulse.coreapi", importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    @ArchTest
    static final ArchRule domainIsFrameworkFree = HexagonalRules.DOMAIN_IS_FRAMEWORK_FREE;

    @ArchTest
    static final ArchRule domainDoesNotUseOuterLayers = HexagonalRules.DOMAIN_DOES_NOT_USE_OUTER_LAYERS;

    @ArchTest
    static final ArchRule applicationIsFrameworkFree = HexagonalRules.APPLICATION_IS_FRAMEWORK_FREE;

    @ArchTest
    static final ArchRule applicationDoesNotUseAdapters = HexagonalRules.APPLICATION_DOES_NOT_USE_ADAPTERS;

    @ArchTest
    static final ArchRule portsAreInterfaces = HexagonalRules.PORTS_ARE_INTERFACES;

    @ArchTest
    static final ArchRule layersFollowTheOnionModel = HexagonalRules.ONION;
}
