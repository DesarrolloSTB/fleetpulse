# ADR-002: Backend framework

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
FleetPulse needs a backend for core business logic, a TCP/HTTP GPS telemetry gateway (port 5001), an API gateway, and an AI assistant service, maintained by a 3-person student team with Java experience.

## Options
1. **Spring Boot (Java 21):** Mature ecosystem, built-in OAuth2 Resource Server support for Keycloak, strong typing, and Spring Cloud Gateway support.
2. **Node.js (Express/NestJS) or FastAPI (Python):** Faster initial scaffolding, but less uniform across team skills and weaker JVM concurrency/TCP tooling for the GPS gateway.

## Decision
Use Spring Boot (Java 21) for the backend services (`core-api`, `gps-gateway`, `api-gateway`, `assistant`) because it gives the team one consistent stack, native OAuth2/JWT integration with Keycloak, and solid libraries for hexagonal architecture.

## Consequences
- **Good:** Shared conventions across all four backend services, strong IDE/testing support (JUnit 5, Testcontainers), and direct compatibility with Spring Cloud Gateway.
- **Bad:** Higher memory footprint per container on AWS ECS Fargate and slower cold-start/build times compared to lightweight Node/Python services.

## Versions
- **Spring Boot 4.1.3** (4.1.x line; OSS support until 2027-07). Spring Boot 3.5 ended support on 2026-06-30.
- **Java 21**, applied through Gradle's Java toolchain.
- **Gradle wrapper 8.14.8** with Kotlin DSL (`gradle/wrapper/gradle-wrapper.properties`, `gradlew`).
- Starters `spring-boot-starter-webmvc` and `spring-boot-starter-webmvc-test`, reflecting the starter modularization introduced in Spring Boot 4.
