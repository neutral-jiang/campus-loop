package com.campusloop.security;

import com.campusloop.common.exception.BusinessException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * JWT 生成与校验的公共实现。登录接口由 A 域调用 generate，其他模块只调用 parse。
 */
@Service
public class JwtTokenService {

    private final SecretKey signingKey;
    private final JwtProperties properties;

    public JwtTokenService(JwtProperties properties) {
        this.properties = properties;
        this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public String generate(LoginUser user) {
        Instant now = Instant.now();
        Instant expiration = now.plusSeconds(properties.expireMinutes() * 60);
        return Jwts.builder()
                .subject(String.valueOf(user.id()))
                .claim("username", user.username())
                .claim("role", user.role())
                .issuer(properties.issuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(signingKey)
                .compact();
    }

    public LoginUser parse(String token) {
        if (token == null || token.isBlank()) {
            throw BusinessException.unauthorized("登录状态无效或已过期");
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(properties.issuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            Long userId = Long.valueOf(claims.getSubject());
            String username = claims.get("username", String.class);
            String role = claims.get("role", String.class);
            if (username == null || role == null) {
                throw BusinessException.unauthorized("登录状态无效或已过期");
            }
            return new LoginUser(userId, username, role);
        } catch (JwtException | IllegalArgumentException ex) {
            throw BusinessException.unauthorized("登录状态无效或已过期");
        }
    }
}
