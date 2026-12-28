package com.campusloop.payment.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.payment.dto.PayMembershipOrderRequest;
import com.campusloop.payment.service.MockPaymentService;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "模拟支付", description = "会员订单模拟支付（不对接真实渠道，重复成功支付幂等）")
@RequireRole({"USER", "MERCHANT"})
@RestController
@RequestMapping("/api/v1/membership")
public class MockPaymentController {

    private final MockPaymentService mockPaymentService;

    public MockPaymentController(MockPaymentService mockPaymentService) {
        this.mockPaymentService = mockPaymentService;
    }

    @Operation(summary = "模拟支付会员订单", description = "result=SUCCESS 时延长会员有效期；result=FAILED 时标记失败。已支付订单重复调用直接返回原结果。")
    @PostMapping("/orders/{orderId}/pay")
    public ApiResponse<MembershipOrderView> pay(@CurrentUser LoginUser user,
                                                @PathVariable Long orderId,
                                                @Valid @RequestBody PayMembershipOrderRequest request) {
        return ApiResponse.ok(mockPaymentService.pay(orderId, user.id(), request.result()));
    }
}
