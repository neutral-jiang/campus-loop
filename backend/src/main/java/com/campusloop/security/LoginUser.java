package com.campusloop.security;

/**
 * 当前登录用户。由 JWT 解析得到，供 Controller 方法参数使用。
 */
public record LoginUser(Long id, String username, String role) {
}
