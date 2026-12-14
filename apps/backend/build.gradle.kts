// Conventions are applied per module via build-logic plugins.
plugins {
    alias(libs.plugins.dependencycheck) apply false
}

// OWASP Dependency-Check (FTW-101, OWASP A06) for every backend service.
//
// Applied to any subproject with the Java plugin, so a new services/*
// module is scanned without editing this file. The NVD API key is optional but
// recommended: without it the first update takes much longer because NVD
// throttles the requests. The data directory lives in the root build so
// local runs cache one copy of the NVD database.
subprojects {
    pluginManager.withPlugin("java") {
        // CI sets NVD_API_KEY; local runs read nvdApiKey from ~/.gradle/gradle.properties.
        // Never put the key in the repository's gradle.properties.
        val nvdApiKey = (providers.environmentVariable("NVD_API_KEY").orNull
            ?: providers.gradleProperty("nvdApiKey").orNull)
            ?.takeIf { it.isNotBlank() }

        apply(plugin = "org.owasp.dependencycheck")
        configure<org.owasp.dependencycheck.gradle.extension.DependencyCheckExtension> {
            formats = listOf("HTML", "SARIF")
            // Start at 9.0 (critical only): the reports stay visible in code scanning
            // and the build fails only on a critical advisory. Lower it once the
            // current backlog is clean (see docs/specs/FTW-101.md).
            failBuildOnCVSS = 9.0f
            suppressionFile = rootProject.file("gradle/dependency-check-suppressions.xml").absolutePath
            data.directory = rootProject.layout.buildDirectory
                .dir("dependency-check-data")
                .get()
                .asFile
                .absolutePath
            if (nvdApiKey != null) {
                nvd.apiKey = nvdApiKey
            }
            // Skip the NVD download when a restored cache is less than 24 hours old.
            nvd.validForHours = 24
            // Without a key NVD throttles the download and often answers 503. Then an update
            // error only logs a warning and the scan uses the cached data; with a key (the CI
            // secret NVD_API_KEY) an update error still fails the build.
            failOnError = nvdApiKey != null
        }
    }
}
