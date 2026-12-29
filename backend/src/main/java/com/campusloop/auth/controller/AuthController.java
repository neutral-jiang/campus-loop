package com.campusloop.auth.controller;

import com.campusloop.auth.dto.AuthDtos.LoginReq;
import com.campusloop.auth.dto.AuthDtos.LoginVO;
import com.campusloop.auth.dto.AuthDtos.RegisterReq;
import com.campusloop.auth.dto.AuthDtos.UserSelfVO;
import com.campusloop.auth.service.AuthService;
import com.campusloop.common.api.ApiResponse;
import com.campusloop.security.PublicEndpoint;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "认证", description = "注册、登录；Token 由公共层 JwtTokenService 签发")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PublicEndpoint
    @Operation(summary = "注册普通用户或商家账号")
    @PostMapping("/register")
    public ApiResponse<UserSelfVO> register(@Valid @RequestBody RegisterReq request) {
        return ApiResponse.ok(authService.register(request));
    }

    @PublicEndpoint
    @Operation(summary = "登录并获取 JWT")
    @PostMapping("/login")
    public ApiResponse<LoginVO> login(@Valid @RequestBody LoginReq request) {
        return ApiResponse.ok(authService.login(request));
    }
}
