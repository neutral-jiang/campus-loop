package com.campusloop.order.service.impl;

import com.campusloop.common.exception.BusinessException;
import com.campusloop.order.api.OrderQueryService;
import com.campusloop.order.api.ReviewableOrder;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrderQueryServiceImpl implements OrderQueryService {

    private final TradeOrderMapper tradeOrderMapper;

    public OrderQueryServiceImpl(TradeOrderMapper tradeOrderMapper) {
        this.tradeOrderMapper = tradeOrderMapper;
    }

    @Override
    public ReviewableOrder getReviewableOrder(Long orderId, Long buyerId) {
        if (buyerId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        if (orderId == null) {
            throw BusinessException.badRequest("订单 ID 不能为空");
        }
        TradeOrder order = tradeOrderMapper.selectById(orderId);
        if (order == null) {
            throw BusinessException.notFound("订单不存在");
        }
        if (!buyerId.equals(order.getBuyerId())) {
            throw BusinessException.forbidden("无权评价该订单");
        }
        if (order.getStatus() != OrderStatus.COMPLETED) {
            throw BusinessException.conflict("订单尚未完成，暂不能评价");
        }
        return new ReviewableOrder(order.getId(), order.getSellerId(), order.getItemId());
    }
}
