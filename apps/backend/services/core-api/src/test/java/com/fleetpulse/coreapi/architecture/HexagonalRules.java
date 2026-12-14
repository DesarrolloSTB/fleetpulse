package com.fleetpulse.coreapi.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.onionArchitecture;

import com.tngtech.archunit.lang.ArchRule;

/**
 * Hexagonal (ports and adapters) rules of core-api (FTW-57, ADR-016, ADR-029).
 *
 * <p>The rules live here, apart from the test class, so {@code HexagonalRulesCatchViolationsTest}
 * can check them against a broken example and prove they really fail.
 */
final class HexagonalRules {

    static final String DOMAIN = "..domain..";
    static final String APPLICATION = "..application..";
    static final String ADAPTERS = "..adapters..";

    /** Framework and infrastructure packages that only adapters may use. */
    static final String[] FRAMEWORKS = {
            "org.springframework..",
            "jakarta.persistence..",
            "org.hibernate..",
            "com.fasterxml.jackson..",
            "tools.jackson..",
            "org.bson..",
            "com.mongodb..",
            "io.lettuce..",
            "software.amazon..",
    };

    /** Criterion 1 of FTW-57: a JPA (or Spring) import in {@code domain} breaks the build. */
    static final ArchRule DOMAIN_IS_FRAMEWORK_FREE = noClasses()
            .that().resideInAPackage(DOMAIN)
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
            .because("the domain is plain Java: Spring, JPA, Jackson and AWS belong to the adapters");

    static final ArchRule DOMAIN_DOES_NOT_USE_OUTER_LAYERS = noClasses()
            .that().resideInAPackage(DOMAIN)
            .should().dependOnClassesThat().resideInAnyPackage(APPLICATION, ADAPTERS)
            .because("the domain is the center of the hexagon and knows nothing outside it");

    static final ArchRule APPLICATION_IS_FRAMEWORK_FREE = noClasses()
            .that().resideInAPackage(APPLICATION)
            .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
            .because("use cases and ports are plain Java; Spring wires them in adapters.config");

    static final ArchRule APPLICATION_DOES_NOT_USE_ADAPTERS = noClasses()
            .that().resideInAPackage(APPLICATION)
            .should().dependOnClassesThat().resideInAPackage(ADAPTERS)
            .because("use cases talk to the outside only through ports (dependency inversion)");

    static final ArchRule PORTS_ARE_INTERFACES = classes()
            .that().resideInAPackage("..application.port..")
            .should().beInterfaces()
            .because("a port is a contract; the adapter is the implementation");

    /** The whole picture: domain in the center, then application, then independent adapters. */
    static final ArchRule ONION = onionArchitecture()
            .domainModels(DOMAIN)
            .applicationServices(APPLICATION)
            .adapter("web", "..adapters.in..")
            .adapter("out", "..adapters.out..")
            .adapter("security", "..adapters.security..")
            .adapter("config", "..adapters.config..")
            .withOptionalLayers(true);

    private HexagonalRules() {
    }
}
