package com.campusloop.membership.vo;

import com.campusloop.common.util.MoneyUtils;
import com.campusloop.membership.enums.MembershipPlan;

public record MembershipPlanView(
        String planCode,
        String planName,
        String amount,
        int durationDays) {

    public static MembershipPlanView from(MembershipPlan plan) {
        return new MembershipPlanView(
                plan.getCode(),
                plan.getPlanName(),
                MoneyUtils.format(plan.getPrice()),
                plan.getDurationDays());
    }
}
