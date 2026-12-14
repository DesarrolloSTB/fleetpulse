pluginManagement {
    includeBuild("build-logic")
}

rootProject.name = "fleetpulse-backend"

listOf("services", "libs").forEach { parent ->
    file(parent).listFiles()
        ?.filter { it.isDirectory && it.resolve("build.gradle.kts").exists() }
        ?.sortedBy { it.name }
        ?.forEach { include(":$parent:${it.name}") }
}
