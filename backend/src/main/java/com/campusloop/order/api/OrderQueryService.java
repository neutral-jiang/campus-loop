package com.campusloop.order.api;

import java.util.List;

/**
 * 订单域提供给其他业务域的只读查询接口。
 */
public interface OrderQueryService {

    /**
     * 获取可评价订单；仅订单买家且订单已完成时返回。
     *
     * @throws com.campusloop.common.exception.BusinessException 订单不存在(404)、非买家(403)、
     *         订单未完成(409)；缺少当前用户时 401
     */
    ReviewableOrder getReviewableOrder(Long orderId, Long buyerId);

    /**
     * 查询买家本人已完成订单，供评价入口展示；只读，不返回其他买家订单。
     */
    List<ReviewableOrder> listCompletedOrders(Long buyerId);
}
