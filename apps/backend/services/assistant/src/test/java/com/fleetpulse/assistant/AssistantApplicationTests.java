package com.fleetpulse.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// FTW-78: default configuration (ASSISTANT_LLM_PROVIDER=none), so the context starts without an API key.
@SpringBootTest
class AssistantApplicationTests {

    @Test
    void contextLoads() {
    }
}
