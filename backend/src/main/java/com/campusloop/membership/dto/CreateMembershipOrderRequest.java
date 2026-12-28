package com.campusloop.membership.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateMembershipOrderRequest(
        @NotBlank(message = "会员套餐不能为空")
        String planCode) {
}
