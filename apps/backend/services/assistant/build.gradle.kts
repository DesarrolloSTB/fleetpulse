plugins {
    id("fleetpulse.spring-service")
}

springBoot {
    mainClass.set("com.fleetpulse.assistant.AssistantApplication")
}

dependencies {
    implementation(project(":libs:web-security"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")

    // FTW-78: Spring AI (BOM in gradle/libs.versions.toml), OpenAI-compatible chat model. The
    // chat model is off unless ASSISTANT_LLM_PROVIDER=openai (see application.yml), so the
    // service and its tests start without an API key.
    implementation(platform(libs.spring.ai.bom))
    implementation("org.springframework.ai:spring-ai-starter-model-openai")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
}
