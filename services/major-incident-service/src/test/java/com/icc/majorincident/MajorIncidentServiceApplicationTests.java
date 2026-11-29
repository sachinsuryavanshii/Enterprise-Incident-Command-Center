package com.icc.majorincident;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "servicenow.mock-mode=true",
        "JWT_SECRET=major-incident-context-test-secret-12345"
})
class MajorIncidentServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
