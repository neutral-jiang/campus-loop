package com.campusloop.membership.vo;

import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.entity.MembershipOrder;

/**
 * 当前用户会员资格。validUntil 返回最近一次已支付订单的到期时间，即使已过期也返回，便于前端提示续费。
 */
public record MembershipStatusView(
        boolean active,
        String validUntil,
        String planCode,
        String planName) {

    public static MembershipStatusView inactive() {
        return new MembershipStatusView(false, null, null, null);
    }

    public static MembershipStatusView from(MembershipOrder latestPaid, boolean active) {
        if (latestPaid == null) {
            return inactive();
        }
        return new MembershipStatusView(
                active,
                TimeUtils.format(latestPaid.getValidUntil()),
                latestPaid.getPlanCode(),
                latestPaid.getPlanName());
    }
}
