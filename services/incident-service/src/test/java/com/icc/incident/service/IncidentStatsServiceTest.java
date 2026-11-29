package com.icc.incident.service;

import com.icc.incident.dto.IncidentStatsResponse;
import com.icc.incident.servicenow.ServiceNowClient;
import com.icc.incident.servicenow.ServiceNowDtos.PagedRemoteIncidents;
import com.icc.incident.servicenow.ServiceNowDtos.ServiceNowRemoteIncident;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentStatsServiceTest {

    @Mock
    private ServiceNowClient client;

    @Test
    void stats_aggregatesFromLiveServiceNowIncidents() {
        ServiceNowRemoteIncident i1 = new ServiceNowRemoteIncident("s1", "INC1", "A", "A",
                "1", "New", "1", "1", "1", "Network", "network", "vpn", "VPN",
                "g1", "Network", "", "", "u1", "Rohan",
                "", "", "", "", "", "", "", "", "", "", "", "", "", "",
                "INC1", "2026-11-28 08:00:00", "", "", "2026-11-28 08:00:00");
        ServiceNowRemoteIncident i2 = new ServiceNowRemoteIncident("s2", "INC2", "B", "B",
                "6", "Resolved", "2", "2", "3", "Software", "software", "application_error", "Application Error",
                "g2", "Application", "u2", "Vino", "u1", "Rohan",
                "Fixed", "Done", "", "", "", "", "", "", "", "", "", "", "", "",
                "INC2", "2026-11-28 08:00:00", "2026-11-28 09:00:00", "", "2026-11-28 09:00:00");
        when(client.queryIncidents("ORDERBYDESCsys_updated_on", 0, 200))
                .thenReturn(new PagedRemoteIncidents(List.of(i1, i2), 2));

        IncidentStatsService statsService = new IncidentStatsService(client);
        IncidentStatsResponse res = statsService.stats(7, LocalDate.of(2026, 11, 28));

        assertEquals(2, res.total());
        assertEquals(1, res.open());
        assertEquals(1, res.criticalOpen());
        assertEquals(1, res.resolvedToday());
    }
}
