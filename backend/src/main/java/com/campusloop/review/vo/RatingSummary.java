package com.campusloop.review.vo;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 商家/商品信誉汇总：平均分保留 1 位小数；无评价时平均分 null、数量 0。
 */
public record RatingSummary(String averageRating, long reviewCount) {

    public static RatingSummary of(long count, BigDecimal sum) {
        if (count <= 0) {
            return new RatingSummary(null, 0);
        }
        BigDecimal average = sum.divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP);
        return new RatingSummary(average.toPlainString(), count);
    }
}
