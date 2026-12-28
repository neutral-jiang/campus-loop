package com.campusloop.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * 测试专用 Token 签发器。生产代码的 Token 签发属于 A 域，不在公共层提供。
 */
public final class TestJwtIssuer {

    private TestJwtIssuer() {
    }

    public static String issue(JwtProperties properties, LoginUser user) {
        SecretKey key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        Instant expiration = now.plusSeconds(properties.expireMinutes() * 60);
        return Jwts.builder()
                .subject(String.valueOf(user.id()))
                .claim("username", user.username())
                .claim("role", user.role())
                .issuer(properties.issuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(key)
                .compact();
    }
}
