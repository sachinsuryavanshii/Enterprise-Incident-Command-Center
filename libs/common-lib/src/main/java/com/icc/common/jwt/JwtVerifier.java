package com.icc.common.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Verifies ICC gateway/service JWTs issued from ServiceNow credentials and group/role memberships.
 * Enforces Guideline 7 on tokens: every subject must carry at least one group and at least one role.
 */
public class JwtVerifier {

    private final SecretKey key;

    public JwtVerifier(String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public JwtClaims verify(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String userSysId = claims.getSubject();
            if (userSysId == null || userSysId.isBlank()) {
                throw new InvalidTokenException("Token has no subject (ServiceNow user sys_id)");
            }

            List<String> roles = extractStringList(claims.get("roles"));
            if (roles.isEmpty()) {
                throw new InvalidTokenException("Token has no roles");
            }

            String email = claims.get("email", String.class);
            if (email == null || email.isBlank()) {
                email = claims.get("username", String.class);
            }
            String fullName = claims.get("fullName", String.class);
            String group = claims.get("group", String.class);
            String groupSysId = claims.get("groupSysId", String.class);

            List<String> groups = extractStringList(claims.get("groups"));
            if (groups.isEmpty() && group != null && !group.isBlank()) {
                groups = List.of(group.trim());
            }
            if (groups.isEmpty()) {
                throw new InvalidTokenException("User must belong to at least one group");
            }

            List<String> groupSysIds = extractStringList(claims.get("groupSysIds"));
            if (groupSysIds.isEmpty() && groupSysId != null && !groupSysId.isBlank()) {
                groupSysIds = List.of(groupSysId.trim());
            }

            return new JwtClaims(
                    userSysId.trim(),
                    email,
                    fullName,
                    (group != null && !group.isBlank()) ? group.trim() : groups.get(0),
                    (groupSysId != null && !groupSysId.isBlank()) ? groupSysId.trim()
                            : (groupSysIds.isEmpty() ? null : groupSysIds.get(0)),
                    groups,
                    groupSysIds,
                    roles);
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("Invalid or expired token", e);
        }
    }

    private static List<String> extractStringList(Object raw) {
        if (!(raw instanceof Collection<?> collection)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object item : collection) {
            if (item != null) {
                String text = item.toString().trim();
                if (!text.isEmpty()) {
                    out.add(text);
                }
            }
        }
        return List.copyOf(out);
    }
}
