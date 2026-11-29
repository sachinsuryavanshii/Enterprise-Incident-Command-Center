package com.icc.incident;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "servicenow.mock-mode=true",
        "servicenow.scheduler-enabled=false",
        "JWT_SECRET=incident-context-test-secret-incident-12345"
})
class IncidentServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
