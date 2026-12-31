plugins {
    id("fleetpulse.spring-service")
    alias(libs.plugins.openapi.generator)
}

springBoot {
    mainClass.set("com.fleetpulse.coreapi.CoreApiApplication")
}

// Spring Boot 4.2.0 still manages the MongoDB driver at 5.13.0, which has CVE-2026-129932
// (FTW-101), fixed in 5.15.0. Remove this override once the Boot BOM ships >= 5.15.0.
extra["mongodb.version"] = "5.15.0"

val swaggerUi by configurations.creating

tasks.processResources {
    from(rootProject.file("../../packages/api-contract")) {
        include("openapi.yaml", "components.yaml", "paths/*.yaml")
        into("docs")
    }
    from(swaggerUi.elements.map { zipTree(it.single().asFile) }) {
        include("META-INF/resources/webjars/swagger-ui/*/swagger-ui-bundle.js",
            "META-INF/resources/webjars/swagger-ui/*/swagger-ui.css")
        eachFile { path = "docs/$name" }
        includeEmptyDirs = false
    }
}

dependencies {
    swaggerUi("org.webjars:swagger-ui:5.32.0") { isTransitive = false }
    implementation(libs.aws.dynamodb)
    implementation(project(":libs:sentry-privacy"))
    implementation(project(":libs:web-security"))
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    // shortcut: no Mongo adapter yet, only the health check; route history (Sprint 4) uses it.
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    // FTW-44: GraphQL endpoint for the fleet dashboard (read-only queries). Version managed by the Boot BOM.
    implementation("org.springframework.boot:spring-boot-starter-graphql")
    // FTW-77: Stripe Checkout and Customer Portal (test mode only).
    implementation(libs.stripe.java)
    // FTW-120: the access token of Firebase Cloud Messaging.
    implementation(libs.google.auth)
    runtimeOnly("org.postgresql:postgresql")
    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    // FTW-44: GraphQL test support (the Boot 4 name of the spring-graphql test starter).
    testImplementation("org.springframework.boot:spring-boot-starter-graphql-test")
    testImplementation("org.springframework.security:spring-security-test")
    // FTW-57: hexagonal layer rules; the JPA API is only for the broken-on-purpose fixture.
    testImplementation(libs.archunit.junit5)
    testImplementation("jakarta.persistence:jakarta.persistence-api")
    // FTW-55: integration tests against real databases in Docker (skipped without Docker).
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-mongodb")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("com.h2database:h2")
}

// FTW-55: the Testcontainers PostgreSQL starts with the real schema of infra/db/postgres.
tasks.test {
    val contract = rootDir.resolve("../../packages/api-contract/paths")
    inputs.dir(contract).withPropertyName("contractPaths")
    systemProperty("fleetpulse.contract-paths", contract.absolutePath)
    val schema = rootDir.resolve("../../infra/db/postgres/schema.sql")
    inputs.file(schema).withPropertyName("postgresSchema")
    systemProperty("fleetpulse.schema-sql", schema.absolutePath)
    val upgrade = rootDir.resolve("../../infra/db/postgres/upgrade-sprint-4.sql")
    inputs.file(upgrade).withPropertyName("upgradeSql")
    systemProperty("fleetpulse.upgrade-sql", upgrade.absolutePath)
    systemProperty("fleetpulse.scheduling.enabled", "false")
    val realm = rootDir.resolve("../../infra/keycloak/realm-fleetpulse.json")
    inputs.file(realm).withPropertyName("keycloakRealm")
    systemProperty("fleetpulse.realm-file", realm.absolutePath)
    systemProperty("fleetpulse.websocket.redis-forwarding", "false")
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    classDirectories.setFrom(sourceSets.main.get().output.classesDirs.asFileTree.matching {
        include("com/fleetpulse/coreapi/domain/**", "com/fleetpulse/coreapi/application/**")
    })
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.70".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

openApiGenerate {
    generatorName.set("spring")
    inputSpec.set("$rootDir/../../packages/api-contract/openapi.yaml")
    outputDir.set(layout.buildDirectory.dir("generated/openapi"))
    apiPackage.set("com.fleetpulse.coreapi.adapters.in.web.api")
    modelPackage.set("com.fleetpulse.coreapi.adapters.in.web.api.model")
    configOptions.set(
        mapOf(
            "interfaceOnly" to "true",
            "useSpringBoot4" to "true",
            "useJspecify" to "true",
            "requestMappingMode" to "api_interface",
            "useTags" to "true",
            "openApiNullable" to "false",
            "documentationProvider" to "none",
        )
    )
}

sourceSets.main {
    java.srcDir(layout.buildDirectory.dir("generated/openapi/src/main/java"))
}

tasks.named("openApiGenerate") {
    // inputSpec names only openapi.yaml; the files it $refs must also trigger a new generation.
    inputs.files(fileTree("$rootDir/../../packages/api-contract") { include("*.yaml", "paths/*.yaml") })
}

tasks.named("compileJava") {
    dependsOn("openApiGenerate")
}
