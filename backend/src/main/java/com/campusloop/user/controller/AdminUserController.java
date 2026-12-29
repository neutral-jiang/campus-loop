package com.campusloop.user.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.security.RequireRole;
import com.campusloop.user.dto.AdminUserDtos.AdminUserUpdateReq;
import com.campusloop.user.dto.AdminUserDtos.AdminUserVO;
import com.campusloop.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-用户", description = "管理员维护普通用户和商家账号（不含管理员）")
@RequireRole("ADMIN")
@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "分页查询普通用户/商家")
    @GetMapping
    public ApiResponse<PageResult<AdminUserVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(userService.pageUsers(keyword, role, status, page, pageSize));
    }

    @Operation(summary = "查看普通用户/商家")
    @GetMapping("/{id}")
    public ApiResponse<AdminUserVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(userService.getUser(id));
    }

    @Operation(summary = "修改昵称或启用状态")
    @PutMapping("/{id}")
    public ApiResponse<AdminUserVO> update(@PathVariable Long id,
                                           @Valid @RequestBody AdminUserUpdateReq request) {
        return ApiResponse.ok(userService.updateUser(id, request));
    }
}
