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
     * @return 锁定成功后的订单商品快照
     * @throws com.campusloop.common.exception.BusinessException 商品不存在 404；非 ON_SALE 或并发锁定失败 409
     */
    OrderItemSnapshot lockForOrder(Long itemId);

    /**
     * 订单拒绝/取消：恢复 ON_SALE（仅 LOCKED 可恢复）。
     *
     * @throws com.campusloop.common.exception.BusinessException 商品不存在或当前状态不是 LOCKED：409
     */
    void releaseFromOrder(Long itemId);

    /**
     * 订单完成：置为 SOLD（仅 LOCKED 可售出）。
     *
     * @throws com.campusloop.common.exception.BusinessException 商品不存在或当前状态不是 LOCKED：409
     */
    void markSoldFromOrder(Long itemId);
}
