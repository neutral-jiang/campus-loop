package com.campusloop.security;

import com.campusloop.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthInterceptorTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghijklmnopqrstuvwxyz";
    private JwtTokenService jwtTokenService;
    private Set<Long> disabledUserIds;
    private AuthInterceptor interceptor;

    @BeforeEach
    void setUp() {
        jwtTokenService = new JwtTokenService(new JwtProperties(SECRET, "campus-loop-test", 60));
        disabledUserIds = Set.of();
        interceptor = new AuthInterceptor(jwtTokenService, provider(new UserStatusValidator() {
            @Override
            public boolean isEnabled(Long userId) {
                return !disabledUserIds.contains(userId);
            }
        }));
    }

    @Test
    void missingBearerTokenReturns401() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), handler("secured")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));
    }

    @Test
    void validTokenSetsCurrentUser() throws Exception {
        LoginUser user = new LoginUser(1L, "alice", "USER");
        String token = jwtTokenService.generate(user);
        MockHttpServletRequest request = requestWithToken(token);

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), handler("secured"));

        assertThat(allowed).isTrue();
        assertThat(request.getAttribute(AuthInterceptor.CURRENT_USER_ATTRIBUTE)).isEqualTo(user);
        interceptor.afterCompletion(request, new MockHttpServletResponse(), handler("secured"), null);
        assertThat(request.getAttribute(AuthInterceptor.CURRENT_USER_ATTRIBUTE)).isNull();
    }

    @Test
    void disabledAccountReturns401() throws Exception {
        String token = jwtTokenService.generate(new LoginUser(2L, "bob", "MERCHANT"));
        disabledUserIds = Set.of(2L);
        MockHttpServletRequest request = requestWithToken(token);

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), handler("secured")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));
    }

    @Test
    void missingValidatorRejectsToken() throws Exception {
        AuthInterceptor failClosed = new AuthInterceptor(jwtTokenService, provider(null));
        String token = jwtTokenService.generate(new LoginUser(5L, "dave", "USER"));

        assertThatThrownBy(() -> failClosed.preHandle(requestWithToken(token),
                new MockHttpServletResponse(), handler("secured")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));
    }

    @Test
    void validatorFailureRejectsToken() throws Exception {
        AuthInterceptor failClosed = new AuthInterceptor(jwtTokenService, provider(new UserStatusValidator() {
            @Override
            public boolean isEnabled(Long userId) {
                throw new IllegalStateException("validator unavailable");
            }
        }));
        String token = jwtTokenService.generate(new LoginUser(6L, "erin", "USER"));

        assertThatThrownBy(() -> failClosed.preHandle(requestWithToken(token),
                new MockHttpServletResponse(), handler("secured")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));
    }

    @Test
    void wrongRoleReturns403() throws Exception {
        String token = jwtTokenService.generate(new LoginUser(3L, "carol", "USER"));
        MockHttpServletRequest request = requestWithToken(token);

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), handler("adminOnly")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
    }

    @Test
    void matchingRoleIsAllowed() throws Exception {
        String token = jwtTokenService.generate(new LoginUser(4L, "admin", "ADMIN"));
        MockHttpServletRequest request = requestWithToken(token);

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), handler("adminOnly"))).isTrue();
    }

    @Test
    void publicEndpointSkipsAuthentication() throws Exception {
        boolean allowed = interceptor.preHandle(new MockHttpServletRequest("GET", "/api/v1/health"),
                new MockHttpServletResponse(), handler("publicEndpoint"));

        assertThat(allowed).isTrue();
    }

    @Test
    void optionsRequestSkipsAuthentication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/v1/orders");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), handler("secured"))).isTrue();
    }

    private ObjectProvider<UserStatusValidator> provider(UserStatusValidator validator) {
        return new ObjectProvider<>() {
            @Override
            public UserStatusValidator getObject(Object... args) {
                return validator;
            }

            @Override
            public UserStatusValidator getIfAvailable() {
                return validator;
            }

            @Override
            public UserStatusValidator getIfUnique() {
                return validator;
            }

            @Override
            public UserStatusValidator getObject() {
                return validator;
            }
        };
    }

    private MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }

    private HandlerMethod handler(String methodName) throws NoSuchMethodException {
        TestController controller = new TestController();
        Method method = TestController.class.getDeclaredMethod(methodName, HttpServletRequest.class);
        return new HandlerMethod(controller, method);
    }

    static class TestController {
        @PublicEndpoint
        void publicEndpoint(HttpServletRequest request) {
        }

        void secured(HttpServletRequest request) {
        }

        @RequireRole("ADMIN")
        void adminOnly(HttpServletRequest request) {
        }
    }
}
