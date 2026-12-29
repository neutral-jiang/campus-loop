package com.campusloop.support;

import com.campusloop.security.UserStatusValidator;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 集成测试使用的最小账号状态校验器。A 域实现接入前，测试显式提供启用用户，
 * 以验证公共层 fail-closed 行为之外的业务接口。
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestSecurityConfig {

    @Bean
    @Primary
    public UserStatusValidator testUserStatusValidator() {
        return userId -> true;
    }
}
