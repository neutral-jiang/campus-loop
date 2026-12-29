package com.campusloop.user.dto;

import com.campusloop.common.util.TimeUtils;
import com.campusloop.user.entity.SysUser;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AdminUserDtos {

    private AdminUserDtos() {
    }

    /**
     * 管理员只维护昵称和启用状态；字段为空表示不修改。
     */
    public record AdminUserUpdateReq(
            @Size(min = 1, max = 30, message = "昵称长度必须为1-30个字符") String nickname,
            @Pattern(regexp = "ACTIVE|DISABLED", message = "状态只能为 ACTIVE 或 DISABLED") String status) {
    }

    public record AdminUserVO(String id, String username, String nickname, String role, String status,
                              String createdAt, String updatedAt) {

        public static AdminUserVO from(SysUser user) {
            return new AdminUserVO(
                    String.valueOf(user.getId()),
                    user.getUsername(),
                    user.getNickname(),
                    user.getRole(),
                    user.getStatus(),
                    TimeUtils.format(user.getCreatedAt()),
                    TimeUtils.format(user.getUpdatedAt()));
        }
    }
}
