package com.campusloop.membership.api;

/**
 * 供其他业务域判断用户当前是否为有效会员。
 * 会员资格由会员域根据已支付订单的 valid_until 统一维护，其他域不得直接读取 membership_order 表。
 */
public interface MembershipQueryService {

    boolean isActive(Long userId);
}
