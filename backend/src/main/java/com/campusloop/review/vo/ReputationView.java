package com.campusloop.review.vo;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 商家信誉汇总（契约 ReputationVO）：平均分保留 1 位小数；无评价时平均分 null、数量 0。
 */
public record ReputationView(String sellerId, String averageRating, long reviewCount) {

    public static ReputationView of(Long sellerId, long count, BigDecimal sum) {
        String average = null;
        if (count > 0) {
            average = sum.divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP).toPlainString();
        }
        return new ReputationView(String.valueOf(sellerId), average, count);
    }
}
