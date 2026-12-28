plugins {
    id("fleetpulse.spring-service")
}

springBoot {
    mainClass.set("com.fleetpulse.gpsgateway.GpsGatewayApplication")
}

// Same override as core-api: Spring Boot 4.2.0 manages a MongoDB driver with CVE-2026-129932.
extra["mongodb.version"] = "5.15.0"

dependencies {
    implementation(project(":libs:sentry-privacy"))
    // Not transitive: Spring Security would ask the GPS devices for a token.
    implementation(project(":libs:web-security")) { isTransitive = false }
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    // FTW-130: IMEI lookup in PostgreSQL (gps_device). FTW-172: live state in Redis and
    // position history in MongoDB.
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-mongodb")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("com.h2database:h2")
}

tasks.test {
    // Any free port: the tests start more than one Spring context.
    environment("GPS_TCP_PORT", "0")
    val mongoInit = rootDir.resolve("../../infra/db/mongo/10-init-mongo.js")
    inputs.file(mongoInit).withPropertyName("mongoInit")
    systemProperty("fleetpulse.mongo-init", mongoInit.absolutePath)
    val schema = rootDir.resolve("../../infra/db/postgres/schema.sql")
    inputs.file(schema).withPropertyName("postgresSchema")
    systemProperty("fleetpulse.schema-sql", schema.absolutePath)
}
