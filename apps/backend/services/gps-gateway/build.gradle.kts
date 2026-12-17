plugins {
    id("fleetpulse.spring-service")
}

springBoot {
    mainClass.set("com.fleetpulse.gpsgateway.GpsGatewayApplication")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    // FTW-130: IMEI lookup in PostgreSQL (gps_device). FTW-172: live state in Redis.
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testRuntimeOnly("com.h2database:h2")
}

tasks.test {
    // Any free port: the tests start more than one Spring context.
    environment("GPS_TCP_PORT", "0")
}
