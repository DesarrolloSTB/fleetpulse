package com.fleetpulse.coreapi;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:core-api-test")
class CoreApiApplicationTests {

    @Test
    void contextLoads() {
    }
}
