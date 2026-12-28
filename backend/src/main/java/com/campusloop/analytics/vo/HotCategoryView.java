package com.campusloop.analytics.vo;

import com.campusloop.analytics.api.HotCategory;
import com.campusloop.common.util.MoneyUtils;

public record HotCategoryView(
        String categoryId,
        String categoryName,
        long orderCount,
        String tradeAmount) {

    public static HotCategoryView from(HotCategory category) {
        return new HotCategoryView(
                category.categoryId(),
                category.categoryName(),
                category.orderCount(),
                MoneyUtils.format(category.tradeAmount()));
    }
}
