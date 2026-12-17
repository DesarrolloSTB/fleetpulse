import io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("fleetpulse.java-conventions")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

configure<DependencyManagementExtension> {
    imports {
        mavenBom(SpringBootPlugin.BOM_COORDINATES)
    }
}

// Sentry in every Spring service (FTW-63). It reads SENTRY_DSN, SENTRY_ENVIRONMENT and
// SENTRY_TAGS_SERVICE from the environment; with no DSN (local, tests) it sends nothing.
val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
dependencies {
    "implementation"(libs.findLibrary("sentry-spring-boot-4-starter").get())
}
