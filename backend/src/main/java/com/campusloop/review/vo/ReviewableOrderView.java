package com.campusloop.review.vo;

import com.campusloop.common.util.MoneyUtils;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.order.api.ReviewableOrder;

/**
 * 已完成订单的评价入口视图。
 * 商品快照信息通过商品域只读接口补全，不直接查询 item 表；reviewed=true 时前端禁止重复提交。
 */
public record ReviewableOrderView(
        String orderId,
        String sellerId,
        String sellerNickname,
        String itemId,
        String itemTitle,
        String coverUrl,
        String price,
        String categoryName,
        boolean reviewed,
        String reviewId
) {
    public static ReviewableOrderView of(ReviewableOrder order, ItemBrief item,
                                         String sellerNickname, boolean reviewed, Long reviewId) {
        return new ReviewableOrderView(
                String.valueOf(order.orderId()),
                String.valueOf(order.sellerId()),
                sellerNickname,
                String.valueOf(order.itemId()),
                item == null ? null : item.title(),
                item == null ? null : item.coverUrl(),
                item == null ? null : MoneyUtils.format(item.price()),
                item == null ? null : item.categoryName(),
                reviewed,
                reviewId == null ? null : String.valueOf(reviewId)
        );
    }
}
