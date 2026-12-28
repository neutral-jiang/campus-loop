package com.campusloop.membership.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.membership.service.MembershipService;
import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-会员", description = "管理员查询会员订单")
@RequireRole("ADMIN")
@RestController
@RequestMapping("/api/v1/admin/membership")
public class AdminMembershipController {

    private final MembershipService membershipService;

    public AdminMembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    @Operation(summary = "分页查询全部会员订单")
    @GetMapping("/orders")
    public ApiResponse<PageResult<MembershipOrderView>> orders(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(membershipService.listAllOrders(userId, status, page, pageSize));
    }
}
