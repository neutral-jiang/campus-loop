package com.campusloop.order.service;

import com.campusloop.common.api.PageResult;
import com.campusloop.order.dto.OrderCreateRequest;
import com.campusloop.order.vo.OrderView;

/**
 * C 域订单业务接口。
 */
public interface OrderService {

    OrderView createOrder(Long userId, String role, OrderCreateRequest request);

    PageResult<OrderView> listOrders(Long userId, String role, String status, Integer page, Integer pageSize);

    OrderView getOrder(Long userId, String role, Long orderId);

    OrderView confirmOrder(Long userId, String role, Long orderId);

    OrderView rejectOrder(Long userId, String role, Long orderId, String rejectReason);

    OrderView cancelOrder(Long userId, String role, Long orderId);

    OrderView completeOrder(Long userId, String role, Long orderId);
}
