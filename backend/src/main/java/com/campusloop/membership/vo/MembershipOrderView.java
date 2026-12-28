package com.campusloop.membership.vo;

import com.campusloop.common.util.MoneyUtils;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.entity.MembershipOrder;

public record MembershipOrderView(
        String id,
        String orderNo,
        String userId,
        String planCode,
        String planName,
        String amount,
        int durationDays,
        String status,
        String validFrom,
        String validUntil,
        String paidAt,
        String createdAt,
        String updatedAt) {

    public static MembershipOrderView from(MembershipOrder order) {
        return new MembershipOrderView(
                String.valueOf(order.getId()),
                order.getOrderNo(),
                String.valueOf(order.getUserId()),
                order.getPlanCode(),
                order.getPlanName(),
                MoneyUtils.format(order.getAmount()),
                order.getDurationDays() == null ? 0 : order.getDurationDays(),
                order.getStatus() == null ? null : order.getStatus().name(),
                TimeUtils.format(order.getValidFrom()),
                TimeUtils.format(order.getValidUntil()),
                TimeUtils.format(order.getPaidAt()),
                TimeUtils.format(order.getCreatedAt()),
                TimeUtils.format(order.getUpdatedAt()));
    }
}
