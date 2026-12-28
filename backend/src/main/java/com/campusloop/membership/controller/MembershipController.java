package com.campusloop.membership.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.membership.dto.CreateMembershipOrderRequest;
import com.campusloop.membership.service.MembershipService;
import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.membership.vo.MembershipPlanView;
import com.campusloop.membership.vo.MembershipStatusView;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
import com.campusloop.security.PublicEndpoint;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "会员", description = "会员套餐、会员订单与会员资格查询（模拟支付）")
@RestController
@RequestMapping("/api/v1/membership")
public class MembershipController {

    private final MembershipService membershipService;

    public MembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    @PublicEndpoint
    @Operation(summary = "查询会员套餐")
    @GetMapping("/plans")
    public ApiResponse<List<MembershipPlanView>> plans() {
        return ApiResponse.ok(membershipService.listPlans());
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "创建会员订单（金额由后端按套餐计算）")
    @PostMapping("/orders")
    public ApiResponse<MembershipOrderView> create(@CurrentUser LoginUser user,
                                                   @Valid @RequestBody CreateMembershipOrderRequest request) {
        return ApiResponse.ok(membershipService.createOrder(user.id(), request.planCode()));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "查询我的会员订单列表")
    @GetMapping("/orders")
    public ApiResponse<PageResult<MembershipOrderView>> myOrders(
            @CurrentUser LoginUser user,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(membershipService.listMyOrders(user.id(), status, page, pageSize));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "查询我的会员订单详情")
    @GetMapping("/orders/{orderId}")
    public ApiResponse<MembershipOrderView> myOrder(@CurrentUser LoginUser user,
                                                    @PathVariable Long orderId) {
        return ApiResponse.ok(membershipService.getOrder(user.id(), orderId));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "取消待支付会员订单", description = "仅订单所有者可取消 PENDING 订单；其他状态返回 409")
    @PostMapping("/orders/{orderId}/cancel")
    public ApiResponse<MembershipOrderView> cancel(@CurrentUser LoginUser user,
                                                   @PathVariable Long orderId) {
        return ApiResponse.ok(membershipService.cancelOrder(user.id(), orderId));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "查询我的当前会员资格")
    @GetMapping("/me")
    public ApiResponse<MembershipStatusView> myStatus(@CurrentUser LoginUser user) {
        return ApiResponse.ok(membershipService.getMyStatus(user.id()));
    }
}
