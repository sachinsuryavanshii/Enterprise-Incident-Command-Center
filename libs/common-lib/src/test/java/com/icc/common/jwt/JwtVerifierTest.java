package com.icc.common.jwt;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtVerifierTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-1234";
    private static final String OTHER_SECRET = "other-secret-other-secret-other-secret-99";

    private final JwtVerifier verifier = new JwtVerifier(SECRET);

    private String token(String secret, String subject, String group, String groupSysId,
                         List<String> groups, List<String> roles, Date expiry) {
        JwtBuilder builder = Jwts.builder()
                .subject(subject)
                .claim("email", "sai.vivek@icc.com")
                .claim("fullName", "Sai Vivek")
                .expiration(expiry)
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)));
        if (group != null) {
            builder.claim("group", group);
        }
        if (groupSysId != null) {
            builder.claim("groupSysId", groupSysId);
            builder.claim("groupSysIds", List.of(groupSysId));
        }
        if (groups != null) {
            builder.claim("groups", groups);
        }
        if (roles != null) {
            builder.claim("roles", roles);
        }
        return builder.compact();
    }

    private Date inOneHour() {
        return new Date(System.currentTimeMillis() + 3_600_000);
    }

    @Test
    void validToken_returnsClaimsWithServiceNowSysIds() {
        String token = token(SECRET, "77da864e83745f10f6f75529feaad3e2", "Network",
                "287ebd7da9fe198100f92cc8d1d2154e", List.of("Network"), List.of("itil"), inOneHour());

        JwtClaims claims = verifier.verify(token);

        assertEquals("77da864e83745f10f6f75529feaad3e2", claims.userSysId());
        assertEquals("sai.vivek@icc.com", claims.email());
        assertEquals("Sai Vivek", claims.fullName());
        assertEquals("Network", claims.group());
        assertEquals("287ebd7da9fe198100f92cc8d1d2154e", claims.groupSysId());
        assertEquals(List.of("Network"), claims.groups());
        assertEquals(List.of("itil"), claims.roles());
        assertTrue(claims.belongsToGroupSysId("287ebd7da9fe198100f92cc8d1d2154e"));
        assertTrue(claims.isItilEngineer());
        assertFalse(claims.isAdmin());
        assertFalse(claims.isEmployee());
    }

    @Test
    void adminToken_recognizesMultipleRoles() {
        String token = token(SECRET, "87da864e83745f10f6f75529feaad396", "Administration_ICC",
                "fada864e83745f10f6f75529feaad357", List.of("Administration_ICC"),
                List.of("itil", "major_incident_manager", "problem_manager"), inOneHour());

        JwtClaims claims = verifier.verify(token);

        assertTrue(claims.isAdmin());
        assertTrue(claims.hasRole("major_incident_manager"));
        assertTrue(claims.hasRole("problem_manager"));
    }

    @Test
    void employeeToken_hasEmployeePermissions() {
        String token = token(SECRET, "e8eac64e83745f10f6f75529feaad35e", "Employee_ICC",
                "22da864e83745f10f6f75529feaad34b", List.of("Employee_ICC"),
                List.of("sn_incident_read", "catalog"), inOneHour());

        JwtClaims claims = verifier.verify(token);

        assertTrue(claims.isEmployee());
        assertTrue(claims.hasRole("sn_incident_read"));
        assertTrue(claims.hasRole("catalog"));
    }

    @Test
    void missingGroups_isRejectedByGuideline7() {
        String token = token(SECRET, "77da864e83745f10f6f75529feaad3e2", null, null,
                List.of(), List.of("itil"), inOneHour());

        assertThrows(InvalidTokenException.class, () -> verifier.verify(token));
    }

    @Test
    void missingRoles_isRejected() {
        String token = token(SECRET, "77da864e83745f10f6f75529feaad3e2", "Network",
                "287ebd7da9fe198100f92cc8d1d2154e", List.of("Network"), null, inOneHour());

        assertThrows(InvalidTokenException.class, () -> verifier.verify(token));
    }

    @Test
    void expiredToken_isRejected() {
        String token = token(SECRET, "87da864e83745f10f6f75529feaad396", "Administration_ICC", null,
                List.of("Administration_ICC"), List.of("itil"), new Date(System.currentTimeMillis() - 60_000));

        assertThrows(InvalidTokenException.class, () -> verifier.verify(token));
    }

    @Test
    void forgedToken_isRejected() {
        String employee = token(SECRET, "e8eac64e83745f10f6f75529feaad35e", "Employee_ICC",
                "22da864e83745f10f6f75529feaad34b", List.of("Employee_ICC"), List.of("sn_incident_read"), inOneHour());
        String admin = token(SECRET, "87da864e83745f10f6f75529feaad396", "Administration_ICC",
                "fada864e83745f10f6f75529feaad357", List.of("Administration_ICC"),
                List.of("itil", "major_incident_manager"), inOneHour());
        String[] e = employee.split("\\.");
        String[] a = admin.split("\\.");

        assertThrows(InvalidTokenException.class, () -> verifier.verify(e[0] + "." + a[1] + "." + e[2]));
    }

    @Test
    void tokenSignedWithOtherSecret_isRejected() {
        String token = token(OTHER_SECRET, "87da864e83745f10f6f75529feaad396", "Administration_ICC",
                "fada864e83745f10f6f75529feaad357", List.of("Administration_ICC"), List.of("itil"), inOneHour());

        assertThrows(InvalidTokenException.class, () -> verifier.verify(token));
    }

    @Test
    void garbageAndEmptyTokens_areRejected() {
        assertThrows(InvalidTokenException.class, () -> verifier.verify("not-a-token"));
        assertThrows(InvalidTokenException.class, () -> verifier.verify(""));
    }

    @Test
    void shortSecret_failsAtStartup() {
        assertThrows(WeakKeyException.class, () -> new JwtVerifier("short"));
    }
}
