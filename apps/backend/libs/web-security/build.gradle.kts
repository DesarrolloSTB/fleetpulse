// Servlet security pieces shared by the Spring MVC services (core-api, assistant): the Keycloak
// role mapping and the JSON 401/403 answers of the API error format. Not a Spring Boot app.
plugins {
    `java-library`
    id("fleetpulse.java-conventions")
}

dependencies {
    api(platform(libs.spring.boot.dependencies))
    api("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("tools.jackson.core:jackson-databind")
    compileOnly("jakarta.servlet:jakarta.servlet-api")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("jakarta.servlet:jakarta.servlet-api")
    // Gradle bundles its own JUnit launcher; pin it to the Boot BOM version so it matches the engine.
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
