package com.campusloop.security;

import com.campusloop.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnopqrstuvwxyz";
    private final JwtProperties properties = new JwtProperties(SECRET, "campus-loop-test", 60);
    private final JwtTokenService service = new JwtTokenService(properties);

    @Test
    void parseIssuedTokenRoundTrip() {
        LoginUser source = new LoginUser(42L, "gaoze", "MERCHANT");

        String token = TestJwtIssuer.issue(properties, source);
        LoginUser parsed = service.parse(token);

        assertThat(parsed).isEqualTo(source);
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = TestJwtIssuer.issue(properties, new LoginUser(1L, "user", "USER"));
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> service.parse(tampered))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));
    }

    @Test
    void blankTokenIsRejected() {
        assertThatThrownBy(() -> service.parse(" "))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));
    }

    @Test
    void shortSecretIsRejected() {
        assertThatThrownBy(() -> new JwtProperties("short", "campus-loop-test", 60))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
