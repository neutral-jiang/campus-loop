package com.campusloop.order;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.campusloop.analytics.api.HotCategory;
import com.campusloop.analytics.api.TradeMetrics;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import com.campusloop.order.service.impl.OrderMetricsProvider;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OrderMetricsProviderTest {

    private final TradeOrderMapper mapper = mock(TradeOrderMapper.class);
    private final ItemQueryService itemQueryService = mock(ItemQueryService.class);
    private final OrderMetricsProvider provider = new OrderMetricsProvider(mapper, itemQueryService);

    @BeforeAll
    static void initLambdaMetadata() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), TradeOrder.class);
    }

    @Test
    void emptyResultReturnsZeroMetrics() {
        when(mapper.selectList(any())).thenReturn(List.of());

        TradeMetrics metrics = provider.tradeMetrics(LocalDateTime.now(), LocalDateTime.now());

        assertEquals(0, metrics.completedOrderCount());
        assertEquals(0, metrics.completedTradeAmount().compareTo(BigDecimal.ZERO));
        assertEquals(List.of(), provider.hotCategories(LocalDateTime.now(), LocalDateTime.now()));
    }

    @Test
    void countsCompletedOrdersAndSumsOrderPrice() {
        when(mapper.selectList(any())).thenReturn(List.of(
                order(1L, 101L, "10.50", LocalDateTime.now()),
                order(2L, 102L, "20.00", LocalDateTime.now())));

        TradeMetrics metrics = provider.tradeMetrics(
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));

        assertEquals(2, metrics.completedOrderCount());
        assertEquals(new BigDecimal("30.50"), metrics.completedTradeAmount());
    }

    @Test
    void groupsHotCategoriesByItemCategoryAndSortsByCountThenName() {
        LocalDateTime now = LocalDateTime.now();
        when(mapper.selectList(any())).thenReturn(List.of(
                order(1L, 101L, "10.00", now),
                order(2L, 102L, "20.00", now),
                order(3L, 103L, "5.00", now),
                order(4L, 104L, "6.00", now)));
        when(itemQueryService.getBrief(101L)).thenReturn(item(1L, "数码电子"));
        when(itemQueryService.getBrief(102L)).thenReturn(item(1L, "数码电子"));
        when(itemQueryService.getBrief(103L)).thenReturn(item(2L, "图书教材"));
        when(itemQueryService.getBrief(104L)).thenReturn(item(3L, "其他"));

        List<HotCategory> categories = provider.hotCategories(now.minusDays(1), now.plusDays(1));

        assertEquals(3, categories.size());
        assertEquals("数码电子", categories.getFirst().categoryName());
        assertEquals(2, categories.getFirst().orderCount());
        assertEquals(new BigDecimal("30.00"), categories.getFirst().tradeAmount());
        assertEquals("其他", categories.get(1).categoryName());
        assertEquals("图书教材", categories.get(2).categoryName());
    }

    @Test
    void missingItemFallsBackToUncategorisedBucket() {
        when(mapper.selectList(any())).thenReturn(List.of(order(1L, 999L, "3.00", LocalDateTime.now())));
        when(itemQueryService.getBrief(999L)).thenReturn(null);

        List<HotCategory> categories = provider.hotCategories(
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));

        assertEquals(1, categories.size());
        assertEquals(null, categories.getFirst().categoryId());
        assertEquals("未分类", categories.getFirst().categoryName());
        assertEquals(1, categories.getFirst().orderCount());
    }

    private TradeOrder order(Long id, Long itemId, String price, LocalDateTime completedAt) {
        TradeOrder order = new TradeOrder();
        order.setId(id);
        order.setItemId(itemId);
        order.setPrice(new BigDecimal(price));
        order.setStatus(OrderStatus.COMPLETED);
        order.setCompletedAt(completedAt);
        return order;
    }

    private ItemBrief item(Long categoryId, String categoryName) {
        return new ItemBrief(1L, 2L, "商品", new BigDecimal("10.00"), null,
                categoryId, categoryName, "SOLD");
    }
}
