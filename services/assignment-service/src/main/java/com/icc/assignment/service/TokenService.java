package com.icc.assignment.service;

import com.icc.assignment.servicenow.ServiceNowIdentityClient.SnUserRecord;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Issues JWTs from authoritative ServiceNow identity, group, and role records.
 */
@Service
public class TokenService {

    private final SecretKey key;
    private final long expiryMinutes;

    public TokenService(@Value("${JWT_SECRET}") String secret,
                        @Value("${icc.jwt.expiry-minutes:60}") long expiryMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiryMinutes = expiryMinutes;
    }

    public String createToken(SnUserRecord user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirySeconds() * 1000);

        JwtBuilder builder = Jwts.builder()
                .subject(user.sysId())
                .claim("email", user.email())
                .claim("username", user.userName())
                .claim("fullName", user.fullName())
                .claim("groups", user.groupNames())
                .claim("groupSysIds", user.groupSysIds())
                .claim("roles", user.roles())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key);
        if (user.primaryGroupName() != null) {
            builder.claim("group", user.primaryGroupName());
        }
        if (user.primaryGroupSysId() != null) {
            builder.claim("groupSysId", user.primaryGroupSysId());
        }
        return builder.compact();
    }

    public long expirySeconds() {
        return expiryMinutes * 60;
    }
}
