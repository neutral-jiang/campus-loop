package com.campusloop.order.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.order.dto.OrderCreateRequest;
import com.campusloop.order.dto.OrderRejectRequest;
import com.campusloop.order.service.OrderService;
import com.campusloop.order.vo.OrderView;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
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

@Tag(name = "订单", description = "买家下单锁单、商家确认/拒绝、买家取消/完成")
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @RequireRole("USER")
    @Operation(summary = "买家创建订单；需要有效会员和 ON_SALE 商品")
    @PostMapping
    public ApiResponse<OrderView> create(@CurrentUser LoginUser user,
                                         @Valid @RequestBody OrderCreateRequest request) {
        return ApiResponse.ok(orderService.createOrder(user.id(), user.role(), request));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "买家查看买入订单，商家查看卖出订单")
    @GetMapping
    public ApiResponse<PageResult<OrderView>> list(@CurrentUser LoginUser user,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(orderService.listOrders(user.id(), user.role(), status, page, pageSize));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "订单参与者查看订单详情；非参与方返回 404")
    @GetMapping("/{id}")
    public ApiResponse<OrderView> detail(@CurrentUser LoginUser user, @PathVariable Long id) {
        return ApiResponse.ok(orderService.getOrder(user.id(), user.role(), id));
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商品所属商家确认待确认订单")
    @PostMapping("/{id}/confirm")
    public ApiResponse<OrderView> confirm(@CurrentUser LoginUser user, @PathVariable Long id) {
        return ApiResponse.ok(orderService.confirmOrder(user.id(), user.role(), id));
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商品所属商家拒绝待确认订单并释放商品")
    @PostMapping("/{id}/reject")
    public ApiResponse<OrderView> reject(@CurrentUser LoginUser user,
                                          @PathVariable Long id,
                                          @Valid @RequestBody(required = false) OrderRejectRequest request) {
        String reason = request == null ? null : request.rejectReason();
        return ApiResponse.ok(orderService.rejectOrder(user.id(), user.role(), id, reason));
    }

    @RequireRole("USER")
    @Operation(summary = "买家取消待确认订单并释放商品")
    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderView> cancel(@CurrentUser LoginUser user, @PathVariable Long id) {
        return ApiResponse.ok(orderService.cancelOrder(user.id(), user.role(), id));
    }

    @RequireRole("USER")
    @Operation(summary = "买家确认线下交易完成，商品置为 SOLD")
    @PostMapping("/{id}/complete")
    public ApiResponse<OrderView> complete(@CurrentUser LoginUser user, @PathVariable Long id) {
        return ApiResponse.ok(orderService.completeOrder(user.id(), user.role(), id));
    }
}
