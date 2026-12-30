package com.campusloop.order.vo;

import com.campusloop.common.util.MoneyUtils;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.order.entity.TradeOrder;

/**
 * 订单视图。ID 对外为字符串，金额为两位小数字符串，时间统一 yyyy-MM-dd HH:mm:ss。
 */
public record OrderView(
        String id,
        String orderNo,
        String itemId,
        String itemTitle,
        String itemImageUrl,
        String categoryId,
        String categoryName,
        String price,
        String buyerId,
        String buyerNickname,
        String sellerId,
        String sellerNickname,
        String status,
        String buyerRemark,
        String rejectReason,
        String createdAt,
        String confirmedAt,
        String completedAt,
        String cancelledAt
) {

    public static OrderView from(TradeOrder order, ItemBrief item, String buyerNickname,
                                 String sellerNickname) {
        return new OrderView(
                String.valueOf(order.getId()),
                order.getOrderNo(),
                String.valueOf(order.getItemId()),
                item == null ? null : item.title(),
                item == null ? null : item.coverUrl(),
                item == null || item.categoryId() == null ? null : String.valueOf(item.categoryId()),
                item == null ? null : item.categoryName(),
                MoneyUtils.format(order.getPrice()),
                String.valueOf(order.getBuyerId()),
                buyerNickname,
                String.valueOf(order.getSellerId()),
                sellerNickname,
                order.getStatus() == null ? null : order.getStatus().name(),
                order.getBuyerRemark(),
                order.getRejectReason(),
                TimeUtils.format(order.getCreatedAt()),
                TimeUtils.format(order.getConfirmedAt()),
                TimeUtils.format(order.getCompletedAt()),
                TimeUtils.format(order.getCancelledAt())
        );
    }
}
