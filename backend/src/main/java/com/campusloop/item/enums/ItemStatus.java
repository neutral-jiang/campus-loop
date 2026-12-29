package com.campusloop.item.enums;

/**
 * 商品状态。LOCKED/SOLD 只能由订单域经商品域服务触发。
 */
public enum ItemStatus {
    ON_SALE,
    LOCKED,
    SOLD,
    OFF_SHELF;

    public static ItemStatus of(String value) {
        if (value == null) {
            return null;
        }
        for (ItemStatus s : values()) {
            if (s.name().equals(value)) {
                return s;
            }
        }
        return null;
    }
}
