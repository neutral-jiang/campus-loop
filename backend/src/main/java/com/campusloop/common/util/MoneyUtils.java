package com.campusloop.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 金额对外统一为两位小数字符串，避免 JavaScript 精度问题。
 */
public final class MoneyUtils {

    private MoneyUtils() {
    }

    public static String format(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        return safe.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
