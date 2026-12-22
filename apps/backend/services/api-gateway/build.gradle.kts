plugins {
    id("fleetpulse.spring-service")
}

springBoot {
    mainClass.set("com.fleetpulse.apigateway.ApiGatewayApplication")
}

configure<io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension> {
    imports {
        mavenBom(libs.spring.cloud.dependencies.get().toString())
    }
}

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
    implementation(project(":libs:sentry-privacy"))
    implementation("org.springframework.cloud:spring-cloud-starter-gateway-server-webflux")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-data-redis-reactive")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    testImplementation("org.springframework.boot:spring-boot-starter-webflux-test")
    testImplementation("org.springframework.security:spring-security-test")
}
