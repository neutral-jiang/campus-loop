package com.campusloop.membership.enums;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;

/**
 * 会员套餐。当前课程范围只提供月度会员（9.90 元/30 天），价格由后端固定，不接受客户端传入金额。
 */
public enum MembershipPlan {

    MONTHLY("MONTHLY", "月度会员", new BigDecimal("9.90"), 30);

    private final String code;
    private final String planName;
    private final BigDecimal price;
    private final int durationDays;

    MembershipPlan(String code, String planName, BigDecimal price, int durationDays) {
        this.code = code;
        this.planName = planName;
        this.price = price;
        this.durationDays = durationDays;
    }

    public String getCode() {
        return code;
    }

    public String getPlanName() {
        return planName;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getDurationDays() {
        return durationDays;
    }

    public static Optional<MembershipPlan> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(plan -> plan.code.equalsIgnoreCase(code.trim()))
                .findFirst();
    }
}
