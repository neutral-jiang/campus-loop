package com.campusloop.security;

/**
 * 账号启用状态校验扩展点。由 A 域（账户模块）实现，公共拦截器每次请求都会调用，
 * 从而保证被停用账号的已签发 Token 也不可继续访问。
 */
public interface UserStatusValidator {

    boolean isEnabled(Long userId);
}
