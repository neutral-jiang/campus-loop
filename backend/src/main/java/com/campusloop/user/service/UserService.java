package com.campusloop.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.security.UserStatusValidator;
import com.campusloop.user.dto.AdminUserDtos.AdminUserUpdateReq;
import com.campusloop.user.dto.AdminUserDtos.AdminUserVO;
import com.campusloop.user.entity.SysUser;
import com.campusloop.user.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A 域账户服务：对外只读查询、账号启用状态校验、管理员维护普通用户/商家。
 */
@Service
@Transactional(readOnly = true)
public class UserService implements UserQueryService, UserStatusValidator {

    private static final Set<String> MANAGED_ROLES = Set.of("USER", "MERCHANT");
    private static final Set<String> USER_STATUSES = Set.of("ACTIVE", "DISABLED");

    private final UserMapper userMapper;

    public UserService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public UserBrief getBrief(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            return null;
        }
        return new UserBrief(user.getId(), user.getUsername(), user.getNickname(), user.getRole(), user.getStatus());
    }

    @Override
    public boolean isEnabled(Long userId) {
        if (userId == null) {
            return false;
        }
        SysUser user = userMapper.selectById(userId);
        return user != null && "ACTIVE".equals(user.getStatus());
    }

    public PageResult<AdminUserVO> pageUsers(String keyword, String role, String status, Integer page, Integer pageSize) {
        PageQuery query = PageQuery.of(page, pageSize);
        String roleFilter = normalizeFilter(role);
        if (roleFilter != null && !MANAGED_ROLES.contains(roleFilter)) {
            throw BusinessException.badRequest("角色筛选只能为 USER 或 MERCHANT");
        }
        String statusFilter = normalizeFilter(status);
        if (statusFilter != null && !USER_STATUSES.contains(statusFilter)) {
            throw BusinessException.badRequest("状态筛选只能为 ACTIVE 或 DISABLED");
        }
        String keywordFilter = trimToNull(keyword);

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getRole, List.of("USER", "MERCHANT"));
        if (roleFilter != null) {
            wrapper.eq(SysUser::getRole, roleFilter);
        }
        if (statusFilter != null) {
            wrapper.eq(SysUser::getStatus, statusFilter);
        }
        if (keywordFilter != null) {
            wrapper.and(w -> w.like(SysUser::getUsername, keywordFilter)
                    .or()
                    .like(SysUser::getNickname, keywordFilter));
        }
        wrapper.orderByDesc(SysUser::getCreatedAt).orderByDesc(SysUser::getId);

        Page<SysUser> result = userMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(result.getRecords().stream().map(AdminUserVO::from).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    public AdminUserVO getUser(Long userId) {
        return AdminUserVO.from(requireManagedUser(userId));
    }

    @Transactional
    public AdminUserVO updateUser(Long userId, AdminUserUpdateReq request) {
        SysUser user = requireManagedUser(userId);
        if (request == null || (request.nickname() == null && request.status() == null)) {
            throw BusinessException.badRequest("至少提供昵称或启用状态之一");
        }
        if (request.nickname() != null) {
            String nickname = request.nickname().trim();
            if (nickname.isEmpty() || nickname.length() > 30) {
                throw BusinessException.badRequest("昵称长度必须为1-30个字符");
            }
            user.setNickname(nickname);
        }
        if (request.status() != null) {
            String status = normalizeFilter(request.status());
            if (status == null || !USER_STATUSES.contains(status)) {
                throw BusinessException.badRequest("状态只能为 ACTIVE 或 DISABLED");
            }
            user.setStatus(status);
        }
        LocalDateTime now = TimeUtils.now();
        user.setUpdatedAt(now);
        userMapper.updateById(user);
        return AdminUserVO.from(user);
    }

    private SysUser requireManagedUser(Long userId) {
        SysUser user = userId == null ? null : userMapper.selectById(userId);
        if (user == null || !MANAGED_ROLES.contains(user.getRole())) {
            // 管理员账号不通过本接口查看或维护，也不泄露其是否存在。
            throw BusinessException.notFound("用户不存在");
        }
        return user;
    }

    private String normalizeFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
