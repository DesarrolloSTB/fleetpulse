import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    java
    jacoco
}

group = "com.fleetpulse"
// shortcut: fixed version, read VERSION again when release-apps/deploy is migrated
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val javaVersion = libs.findVersion("java").get().requiredVersion.toInt()

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaVersion))
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

tasks.named<JacocoReport>("jacocoTestReport") {
    dependsOn(tasks.named("test"))
    reports.xml.required.set(true)
}
