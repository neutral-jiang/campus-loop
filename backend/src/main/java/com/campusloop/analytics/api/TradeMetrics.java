package com.campusloop.analytics.api;

import java.math.BigDecimal;

/**
 * 订单域提供给运营统计接口的交易指标。
 * 仅统计状态为已完成（COMPLETED）的订单，时间范围采用 [from, to)。
 */
public record TradeMetrics(long completedOrderCount, BigDecimal completedTradeAmount) {

    public static TradeMetrics empty() {
        return new TradeMetrics(0, BigDecimal.ZERO);
    }
}
