package com.campusloop.item.enums;

/**
 * 商品成色等级。
 */
public enum ConditionLevel {
    NEW,
    LIKE_NEW,
    GOOD,
    FAIR;

    public static ConditionLevel of(String value) {
        if (value == null) {
            return GOOD;
        }
        for (ConditionLevel c : values()) {
            if (c.name().equals(value)) {
                return c;
            }
        }
        return GOOD;
    }
}
