package com.campusloop.security;

import com.campusloop.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * 公共 JWT 校验拦截器：解析 Bearer Token、校验账号启用状态、校验角色。
 * 未标注 @PublicEndpoint 的 /api/** 接口默认必须登录。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String CURRENT_USER_ATTRIBUTE = LoginUser.class.getName();

    private static final Logger log = LoggerFactory.getLogger(AuthInterceptor.class);

    private final JwtTokenService jwtTokenService;
    private final ObjectProvider<UserStatusValidator> userStatusValidatorProvider;

    public AuthInterceptor(JwtTokenService jwtTokenService,
                           ObjectProvider<UserStatusValidator> userStatusValidatorProvider) {
        this.jwtTokenService = jwtTokenService;
        this.userStatusValidatorProvider = userStatusValidatorProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || !(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        if (AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), PublicEndpoint.class) != null
                || AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), PublicEndpoint.class) != null) {
            return true;
        }

        String token = bearerToken(request);
        if (token == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        LoginUser user = jwtTokenService.parse(token);

        UserStatusValidator validator = userStatusValidatorProvider.getIfAvailable();
        if (validator == null) {
            // 缺少账号状态校验能力时必须拒绝，不能因为 A 域尚未接入而放行任意 Token。
            log.warn("账号状态校验 Bean 未注册，拒绝请求: userId={}", user.id());
            throw BusinessException.unauthorized("账号状态校验不可用");
        }
        boolean enabled;
        try {
            enabled = validator.isEnabled(user.id());
        } catch (RuntimeException ex) {
            log.error("账号状态校验异常，拒绝请求: userId={}", user.id(), ex);
            throw BusinessException.unauthorized("账号状态校验失败");
        }
        if (!enabled) {
            throw BusinessException.unauthorized("账号已停用");
        }

        RequireRole requireRole = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), RequireRole.class);
        if (requireRole == null) {
            requireRole = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequireRole.class);
        }
        if (requireRole != null && !Arrays.asList(requireRole.value()).contains(user.role())) {
            throw BusinessException.forbidden("无权限访问");
        }

        request.setAttribute(CURRENT_USER_ATTRIBUTE, user);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        request.removeAttribute(CURRENT_USER_ATTRIBUTE);
    }

    private String bearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = header.substring(7).trim();
        return token.isEmpty() ? null : token;
    }
}
