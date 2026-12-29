package com.campusloop.order.api;

/**
 * 供评价域校验评价资格使用的订单摘要。
 */
public record ReviewableOrder(Long orderId, Long sellerId, Long itemId) {
}
