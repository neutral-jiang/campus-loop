package com.campusloop.auth.dto;

import com.campusloop.user.entity.SysUser;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterReq(
            @NotBlank(message = "用户名不能为空")
            @Pattern(regexp = "^[A-Za-z0-9_]{4,20}$", message = "用户名必须为4-20位字母、数字或下划线")
            String username,
            @NotBlank(message = "密码不能为空")
            @Size(min = 6, max = 32, message = "密码长度必须为6-32位")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "密码必须同时包含字母和数字")
            String password,
            @NotBlank(message = "昵称不能为空")
            @Size(min = 1, max = 30, message = "昵称长度必须为1-30个字符")
            String nickname,
            @NotBlank(message = "角色不能为空")
            @Pattern(regexp = "USER|MERCHANT", message = "角色只能为 USER 或 MERCHANT")
            String role) {
    }

    public record LoginReq(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password) {
    }

    public record UserSelfVO(String id, String username, String nickname, String role) {

        public static UserSelfVO from(SysUser user) {
            return new UserSelfVO(String.valueOf(user.getId()), user.getUsername(), user.getNickname(), user.getRole());
        }
    }

    public record LoginVO(String token, String tokenType, long expiresIn, UserSelfVO user) {
    }
}
