package com.icc.assignment.service;

import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnGroupRecord;
import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnUserRecord;
import com.icc.common.jwt.JwtClaims;
import com.icc.common.jwt.JwtVerifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenServiceTest {

    private static final String SECRET = "assignment-token-test-secret-1234567890";

    @Test
    void createdToken_carriesServiceNowSysIdsGroupsAndRoles() {
        TokenService tokenService = new TokenService(SECRET, 60);
        JwtVerifier verifier = new JwtVerifier(SECRET);
        SnGroupRecord adminGroup = new SnGroupRecord("fada864e83745f10f6f75529feaad357",
                "Administration_ICC", "Admin group",
                List.of("itil", "major_incident_manager", "problem_manager"), true);
        SnUserRecord user = new SnUserRecord("87da864e83745f10f6f75529feaad396",
                "mohit.bali@icc.com", "mohit.bali@icc.com", "Mohit Bali", true, false,
                List.of(adminGroup), adminGroup.roles());

        String token = tokenService.createToken(user);
        JwtClaims verified = verifier.verify(token);

        assertEquals("87da864e83745f10f6f75529feaad396", verified.userSysId());
        assertEquals("mohit.bali@icc.com", verified.email());
        assertEquals("Mohit Bali", verified.fullName());
        assertEquals("Administration_ICC", verified.group());
        assertEquals("fada864e83745f10f6f75529feaad357", verified.groupSysId());
        assertEquals(List.of("Administration_ICC"), verified.groups());
        assertTrue(verified.isAdmin());
        assertTrue(verified.hasRole("major_incident_manager"));
    }
}
