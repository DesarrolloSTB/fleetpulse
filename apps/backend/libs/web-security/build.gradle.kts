// Servlet security pieces shared by the Spring MVC services (core-api, assistant): the Keycloak
// role mapping, the JSON 401/403 answers of the API error format, the request id and the limit of
// requests per client (gps-gateway uses only the last two). Not a Spring Boot app.
plugins {
    `java-library`
    id("fleetpulse.java-conventions")
}

dependencies {
    api(platform(libs.spring.boot.dependencies))
    api("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("tools.jackson.core:jackson-databind")
    compileOnly("jakarta.servlet:jakarta.servlet-api")
    compileOnly("org.springframework:spring-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-data-redis")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("jakarta.servlet:jakarta.servlet-api")
    testImplementation("org.springframework:spring-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-data-redis")
    // Gradle bundles its own JUnit launcher; pin it to the Boot BOM version so it matches the engine.
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
