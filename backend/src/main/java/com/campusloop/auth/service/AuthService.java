package com.campusloop.auth.service;

import com.campusloop.auth.dto.AuthDtos.LoginReq;
import com.campusloop.auth.dto.AuthDtos.LoginVO;
import com.campusloop.auth.dto.AuthDtos.RegisterReq;
import com.campusloop.auth.dto.AuthDtos.UserSelfVO;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.security.JwtProperties;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.user.entity.SysUser;
import com.campusloop.user.mapper.UserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * A 域认证业务：只负责账号校验/创建与登录，JWT 的签发与验签由公共层 JwtTokenService 完成。
 */
@Service
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;

    public AuthService(UserMapper userMapper, PasswordEncoder passwordEncoder,
                       JwtTokenService jwtTokenService, JwtProperties jwtProperties) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public UserSelfVO register(RegisterReq request) {
        String username = request.username().trim();
        String nickname = request.nickname().trim();
        String role = request.role().trim();
        if (!"USER".equals(role) && !"MERCHANT".equals(role)) {
            throw BusinessException.badRequest("角色只能为 USER 或 MERCHANT");
        }
        if (userMapper.selectByUsernameIgnoreCase(username) != null) {
            throw BusinessException.conflict("用户名已存在");
        }
        LocalDateTime now = TimeUtils.now();
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(nickname);
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setReputationScore(100);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException ex) {
            // 并发注册时由唯一索引兜底，不向调用方暴露数据库错误。
            throw BusinessException.conflict("用户名已存在");
        }
        return UserSelfVO.from(user);
    }

    public LoginVO login(LoginReq request) {
        String username = request.username().trim();
        SysUser user = userMapper.selectByUsernameIgnoreCase(username);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw BusinessException.unauthorized("用户名或密码错误");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw BusinessException.unauthorized("账号已停用");
        }
        String token = jwtTokenService.generate(new LoginUser(user.getId(), user.getUsername(), user.getRole()));
        long expiresIn = jwtProperties.expireMinutes() * 60L;
        return new LoginVO(token, "Bearer", expiresIn, UserSelfVO.from(user));
    }
}
