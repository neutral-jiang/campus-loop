package com.campusloop.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "campus-loop.jwt")
public record JwtProperties(String secret, String issuer, long expireMinutes) {

    public JwtProperties {
        if (secret == null || secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("campus-loop.jwt.secret 至少需要 32 字节");
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "campus-loop";
        }
        if (expireMinutes <= 0) {
            throw new IllegalArgumentException("campus-loop.jwt.expire-minutes 必须大于 0");
        }
    }
}
