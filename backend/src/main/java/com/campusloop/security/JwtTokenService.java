package com.campusloop.security;

import com.campusloop.common.exception.BusinessException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * JWT 校验的公共实现。Token 的注册、登录与签发属于 A 域，本类只负责验签和解析。
 */
@Service
public class JwtTokenService {

    private final SecretKey verificationKey;
    private final JwtProperties properties;

    public JwtTokenService(JwtProperties properties) {
        this.properties = properties;
        this.verificationKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public LoginUser parse(String token) {
        if (token == null || token.isBlank()) {
            throw BusinessException.unauthorized("登录状态无效或已过期");
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(verificationKey)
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
