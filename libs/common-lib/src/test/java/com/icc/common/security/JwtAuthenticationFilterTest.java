package com.icc.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.icc.common.jwt.JwtClaims;
import com.icc.common.jwt.JwtVerifier;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-1234";

    private final JwtVerifier verifier = new JwtVerifier(SECRET);
    private final ErrorResponseWriter writer = new ErrorResponseWriter(new ObjectMapper().findAndRegisterModules());
    private final String internalKey = InternalServiceAuth.deriveKey(SECRET);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(verifier, writer, internalKey);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private String token(String group, List<String> roles) {
        return Jwts.builder()
                .subject("87da864e83745f10f6f75529feaad396")
                .claim("email", "mohit.bali@icc.com")
                .claim("fullName", "Mohit Bali")
                .claim("group", group)
                .claim("groupSysId", "fada864e83745f10f6f75529feaad357")
                .claim("groups", List.of(group))
                .claim("groupSysIds", List.of("fada864e83745f10f6f75529feaad357"))
                .claim("roles", roles)
                .expiration(new Date(System.currentTimeMillis() + 3_600_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void noHeader_passesThroughWithoutLogin() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void nonBearerHeader_passesThroughWithoutLogin() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Basic abc123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void validToken_logsTheUserInWithRolesAndGroups() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION,
                "Bearer " + token("Administration_ICC", List.of("itil", "major_incident_manager")));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        JwtClaims principal = (JwtClaims) authentication.getPrincipal();
        assertEquals("87da864e83745f10f6f75529feaad396", principal.userSysId());
        assertEquals("mohit.bali@icc.com", principal.email());
        assertEquals("Administration_ICC", principal.group());
        assertEquals("fada864e83745f10f6f75529feaad357", principal.groupSysId());
        List<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        assertEquals(List.of("ROLE_itil", "ROLE_major_incident_manager", "GROUP_Administration_ICC"), authorities);
    }

    @Test
    void internalKey_authenticatesInternalRoutes() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/assignment/directory");
        request.addHeader(InternalServiceAuth.HEADER, internalKey);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(InternalServiceAuth.ROLE_INTERNAL_SERVICE)));
    }

    @Test
    void invalidToken_gets401AndStopsTheRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer not-a-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("UNAUTHORIZED"));
        assertNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
