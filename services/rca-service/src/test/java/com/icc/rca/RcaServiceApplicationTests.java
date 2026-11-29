package com.icc.rca;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "servicenow.mock-mode=true",
        "JWT_SECRET=rca-context-test-secret-rca-context-12345"
})
class RcaServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
