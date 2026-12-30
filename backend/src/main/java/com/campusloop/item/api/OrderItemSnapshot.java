package com.campusloop.item.api;

import java.math.BigDecimal;

/**
 * 下单锁定时由商品域返回的不可变快照，供订单域在同一事务内写入订单。
 * coverUrl 为 item_image 中 sort_order 最小（同序号取 id 最小）的图片地址，没有图片时为 null。
 */
public record OrderItemSnapshot(
        Long itemId,
        Long sellerId,
        String title,
        BigDecimal price,
        String coverUrl,
        Long categoryId,
        String categoryName
) {
}
