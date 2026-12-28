package com.campusloop.analytics.api;

import java.math.BigDecimal;

/**
 * 订单域/商品域提供给运营统计接口的热门类别指标。
 * 按已完成订单数降序、类别名称升序返回，最多 5 条。
 */
public record HotCategory(String categoryId, String categoryName, long orderCount, BigDecimal tradeAmount) {
}
