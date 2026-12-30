package com.campusloop.item.api;

/**
 * 商品域提供给其他业务域（会话/订单等）的只读查询接口。
 * 消费方只注入本接口，不直接查询或写入 item/item_image 表。
 */
public interface ItemQueryService {

    /**
     * 查询商品摘要。
     *
     * @param itemId 商品 ID
     * @return 商品摘要（包含状态与首图）；商品不存在时返回 null
     */
    ItemBrief getBrief(Long itemId);
}
