package com.icc.assignment;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "servicenow.mock-mode=true",
        "JWT_SECRET=assignment-context-test-secret-assignment-12345"
})
class AssignmentServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
