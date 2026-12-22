import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    id("fleetpulse.java-conventions")
}

val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
    implementation(platform(libs.spring.boot.dependencies))
    implementation(catalog.findLibrary("sentry-spring-boot-4-starter").get())
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
