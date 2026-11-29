package com.icc.incident.servicenow;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceNowClientTest {

    @Test
    void stateMappings_translateCleanlyBetweenIccAndServiceNow() {
        assertEquals("1", ServiceNowClient.toServiceNowState("NEW"));
        assertEquals("2", ServiceNowClient.toServiceNowState("IN_PROGRESS"));
        assertEquals("6", ServiceNowClient.toServiceNowState("RESOLVED"));
        assertEquals("7", ServiceNowClient.toServiceNowState("CLOSED"));
        assertEquals("8", ServiceNowClient.toServiceNowState("CANCELLED"));

        assertEquals("NEW", ServiceNowClient.toNormalizedStateName("1"));
        assertEquals("IN_PROGRESS", ServiceNowClient.toNormalizedStateName("2"));
        assertEquals("ON_HOLD", ServiceNowClient.toNormalizedStateName("3"));
        assertEquals("RESOLVED", ServiceNowClient.toNormalizedStateName("6"));
        assertEquals("CLOSED", ServiceNowClient.toNormalizedStateName("7"));
        assertEquals("CANCELLED", ServiceNowClient.toNormalizedStateName("8"));
    }

    @Test
    void mockCreateIncident_returnsMappedServiceNowRecord() {
        ServiceNowProperties props = new ServiceNowProperties();
        props.setEnabled(true);
        props.setMockMode(true);
        ServiceNowClient client = new ServiceNowClient(props, RestClient.builder());

        var created = client.createIncident(Map.of(
                "short_description", "Switch outage",
                "description", "Core switch down",
                "category", "network",
                "subcategory", "firewall",
                "impact", "1",
                "urgency", "1",
                "caller_id", "sn-u-rohan"));

        assertEquals("Switch outage", created.shortDescription());
        assertEquals("firewall", created.subcategory());
        assertEquals("1", created.priority());
        assertTrue(!created.sysId().isBlank());

        var subs = client.fetchSubcategories("network");
        assertEquals("network", subs.category());
        assertTrue(subs.subcategories().stream().anyMatch(o -> "vpn".equals(o.value())));
    }
}
