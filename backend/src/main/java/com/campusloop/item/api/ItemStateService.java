package com.campusloop.item.api;

/**
 * 供其他业务域（订单域 #9）联动商品状态的服务接口。
 * 其他域不直接 UPDATE item 表，只能经本接口做原子状态流转。
 */
public interface ItemStateService {

    /**
     * 下单锁定：原子条件更新 ON_SALE -> LOCKED。
     *
     * @param itemId 商品 ID
     * @return true 锁定成功；false 商品不存在或状态不可锁定
     */
    boolean lockForOrder(Long itemId);

    /**
     * 订单拒绝/取消：恢复 ON_SALE（仅 LOCKED 可恢复）。
     */
    boolean releaseToOnSale(Long itemId);

    /**
     * 订单完成：置为 SOLD（仅 LOCKED 可售出）。
     */
    boolean markSold(Long itemId);
}
