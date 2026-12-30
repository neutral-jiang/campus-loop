package com.campusloop.item.api;

import java.math.BigDecimal;

/**
 * 商品域的只读摘要，供会话、订单等业务域跨域读取商品信息。
 * 不返回持久化 Entity，避免其他域持有可写对象。
 */
public record ItemBrief(
        Long id,
        Long sellerId,
        String title,
        BigDecimal price,
        String coverUrl,
        Long categoryId,
        String categoryName,
        String status
) {
    /** 语义别名，便于消费方按商品 ID 命名。 */
    public Long itemId() {
        return id;
    }
}
