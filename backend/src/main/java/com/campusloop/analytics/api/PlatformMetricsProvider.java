package com.campusloop.analytics.api;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 运营统计的跨域数据端口。订单域/商品域在完成表结构后提供 Spring Bean 实现，本域不直接依赖其表。
 * 时间范围为 [fromInclusive, toExclusive)，时区 Asia/Shanghai。
 */
public interface PlatformMetricsProvider {

    TradeMetrics tradeMetrics(LocalDateTime fromInclusive, LocalDateTime toExclusive);

    List<HotCategory> hotCategories(LocalDateTime fromInclusive, LocalDateTime toExclusive);
}
