package com.fleetpulse.coreapi.support;

import java.nio.file.Files;
import java.nio.file.Path;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * FTW-55: real databases for integration tests (Testcontainers).
 *
 * <p>The images are the same as in infra/compose.yaml, so a query that passes here also runs in
 * QA and PROD. PostgreSQL starts with the real schema (infra/db/postgres/schema.sql), mounted in
 * docker-entrypoint-initdb.d exactly like docker compose does.
 */
public final class FleetPulseContainers {

    /** Same image as the postgres service in infra/compose.yaml (PostgreSQL 16 + pgvector). */
    public static final DockerImageName POSTGRES_IMAGE = DockerImageName
            .parse("pgvector/pgvector:0.8.7-pg16")
            .asCompatibleSubstituteFor("postgres");

    /** Same image as the redis service in infra/compose.yaml. */
    public static final DockerImageName REDIS_IMAGE = DockerImageName.parse("redis:7.4.12-alpine");

    public static final int REDIS_PORT = 6379;

    /** Same image as the mongodb service in infra/compose.yaml. */
    public static final DockerImageName MONGO_IMAGE = DockerImageName.parse("mongo:8.0.38");

    private FleetPulseContainers() {
    }

    public static PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(POSTGRES_IMAGE)
                .withDatabaseName("fleetpulse")
                .withCopyFileToContainer(
                        MountableFile.forHostPath(schemaSql()),
                        "/docker-entrypoint-initdb.d/10-schema.sql");
    }

    public static MongoDBContainer mongo() {
        return new MongoDBContainer(MONGO_IMAGE);
    }

    public static GenericContainer<?> redis() {
        return new GenericContainer<>(REDIS_IMAGE).withExposedPorts(REDIS_PORT);
    }

    /**
     * Gradle passes the absolute path in the system property fleetpulse.schema-sql (see
     * core-api/build.gradle.kts). The fallback is the path from apps/backend/services/core-api, which is
     * the working directory when an IDE runs the test.
     */
    public static Path schemaSql() {
        return sqlFile("fleetpulse.schema-sql", "schema.sql");
    }

    /** The Sprint 3 to 4 migration, run by the backfill test; same resolution as schema.sql. */
    public static Path upgradeSql() {
        return sqlFile("fleetpulse.upgrade-sql", "upgrade-sprint-4.sql");
    }

    private static Path sqlFile(String property, String fileName) {
        String configured = System.getProperty(property);
        Path path = configured != null
                ? Path.of(configured)
                : Path.of("..", "..", "..", "infra", "db", "postgres", fileName);
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("PostgreSQL SQL not found: " + path.toAbsolutePath());
        }
        return path;
    }
}
