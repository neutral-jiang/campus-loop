package com.campusloop.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.analytics.api.HotCategory;
import com.campusloop.analytics.api.PlatformMetricsProvider;
import com.campusloop.analytics.api.TradeMetrics;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * C 域的运营指标实现：只读 trade_order，商品分类通过 B 域只读接口补全。
 * 时间范围为 [fromInclusive, toExclusive)，只计入 COMPLETED 订单。
 */
@Service
@Transactional(readOnly = true)
public class OrderMetricsProvider implements PlatformMetricsProvider {

    private static final int HOT_CATEGORY_LIMIT = 5;

    private final TradeOrderMapper tradeOrderMapper;
    private final ItemQueryService itemQueryService;

    public OrderMetricsProvider(TradeOrderMapper tradeOrderMapper, ItemQueryService itemQueryService) {
        this.tradeOrderMapper = tradeOrderMapper;
        this.itemQueryService = itemQueryService;
    }

    @Override
    public TradeMetrics tradeMetrics(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
        List<TradeOrder> orders = completedOrders(fromInclusive, toExclusive);
        BigDecimal amount = orders.stream()
                .map(TradeOrder::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TradeMetrics(orders.size(), amount);
    }

    @Override
    public List<HotCategory> hotCategories(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
        Map<CategoryKey, CategoryAggregate> aggregates = new LinkedHashMap<>();
        for (TradeOrder order : completedOrders(fromInclusive, toExclusive)) {
            ItemBrief item = itemQueryService.getBrief(order.getItemId());
            String categoryId = item == null || item.categoryId() == null
                    ? null : String.valueOf(item.categoryId());
            String categoryName = item == null || item.categoryName() == null || item.categoryName().isBlank()
                    ? "未分类" : item.categoryName();
            CategoryKey key = new CategoryKey(categoryId, categoryName);
            CategoryAggregate aggregate = aggregates.computeIfAbsent(key, ignored -> new CategoryAggregate());
            aggregate.orderCount++;
            aggregate.tradeAmount = aggregate.tradeAmount.add(order.getPrice());
        }
        return aggregates.entrySet().stream()
                .map(entry -> new HotCategory(
                        entry.getKey().categoryId(),
                        entry.getKey().categoryName(),
                        entry.getValue().orderCount,
                        entry.getValue().tradeAmount))
                .sorted(Comparator.comparingLong(HotCategory::orderCount).reversed()
                        .thenComparing(HotCategory::categoryName,
                                Comparator.nullsLast(String::compareTo)))
                .limit(HOT_CATEGORY_LIMIT)
                .toList();
    }

    private List<TradeOrder> completedOrders(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
        return tradeOrderMapper.selectList(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getStatus, OrderStatus.COMPLETED)
                .ge(TradeOrder::getCompletedAt, fromInclusive)
                .lt(TradeOrder::getCompletedAt, toExclusive));
    }

    private record CategoryKey(String categoryId, String categoryName) {
    }

    private static final class CategoryAggregate {
        private long orderCount;
        private BigDecimal tradeAmount = BigDecimal.ZERO;
    }
}
