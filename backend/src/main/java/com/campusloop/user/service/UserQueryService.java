package com.campusloop.user.service;

/**
 * 账户只读查询接口，供 B/C/D 域和公共安全层使用。
 */
public interface UserQueryService {

    UserBrief getBrief(Long userId);

    boolean isEnabled(Long userId);

    record UserBrief(Long id, String username, String nickname, String role, String status) {
    }
}
