package com.campusloop.payment.dto;

import com.campusloop.payment.enums.PaymentOutcome;
import jakarta.validation.constraints.NotNull;

public record PayMembershipOrderRequest(
        @NotNull(message = "模拟支付结果不能为空")
        PaymentOutcome result) {
}
