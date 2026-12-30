package com.campusloop.analytics;

import com.campusloop.analytics.api.HotCategory;
import com.campusloop.analytics.api.PlatformMetricsProvider;
import com.campusloop.analytics.api.TradeMetrics;
import com.campusloop.analytics.config.AnalyticsProperties;
import com.campusloop.analytics.service.impl.AnalyticsServiceImpl;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnalyticsServiceImplTest {

    @Test
    void mergesProviderMetricsAndSortsHotCategories() {
        MembershipOrderMapper mapper = mock(MembershipOrderMapper.class);
        when(mapper.sumPaidAmount(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal("9.90"));
        when(mapper.countPaid(any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(1L);

        PlatformMetricsProvider provider = new PlatformMetricsProvider() {
            @Override
            public TradeMetrics tradeMetrics(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
                assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), fromInclusive);
                assertEquals(LocalDateTime.of(2027, 1, 1, 0, 0), toExclusive);
                return new TradeMetrics(3, new BigDecimal("123.45"));
            }

            @Override
            public List<HotCategory> hotCategories(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
                return List.of(
                        new HotCategory("1", "教材", 2, new BigDecimal("30.00")),
                        new HotCategory("2", "数码", 5, new BigDecimal("80.00")),
                        new HotCategory("3", "运动", 2, new BigDecimal("13.45")));
            }
        };
        ObjectProvider<PlatformMetricsProvider> providerLookup =
                new StaticListableBeanFactory(Map.of("provider", provider))
                        .getBeanProvider(PlatformMetricsProvider.class);
        AnalyticsProperties properties = new AnalyticsProperties();
        properties.setCarbonKgPerOrder(new BigDecimal("2.50"));

        var result = new AnalyticsServiceImpl(mapper, providerLookup, properties)
                .overview(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

        assertTrue(result.metricsAvailable());
        assertEquals("2026-12-01", result.from());
        assertEquals("2026-12-31", result.to());
        assertEquals(3, result.completedOrderCount());
        assertEquals("123.45", result.completedTradeAmount());
        assertEquals("9.90", result.membershipRevenue());
        assertEquals(1, result.membershipOrderCount());
        assertEquals("数码", result.hotCategories().get(0).categoryName());
        assertEquals("教材", result.hotCategories().get(1).categoryName());
        assertEquals("运动", result.hotCategories().get(2).categoryName());
        assertEquals("7.50", result.carbonSavedKg());
    }

    @Test
    void rejectsStartDateAfterEndDate() {
        MembershipOrderMapper mapper = mock(MembershipOrderMapper.class);
        ObjectProvider<PlatformMetricsProvider> providerLookup =
                new StaticListableBeanFactory().getBeanProvider(PlatformMetricsProvider.class);

        BusinessException error = assertThrows(BusinessException.class,
                () -> new AnalyticsServiceImpl(mapper, providerLookup, new AnalyticsProperties())
                        .overview(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)));

        assertEquals(400, error.getCode());
    }

    @Test
    void degradesWithoutProviderWithoutFabricatingTradeMetrics() {
        MembershipOrderMapper mapper = mock(MembershipOrderMapper.class);
        when(mapper.sumPaidAmount(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal("5.00"));
        when(mapper.countPaid(any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(1L);
        ObjectProvider<PlatformMetricsProvider> providerLookup =
                new StaticListableBeanFactory().getBeanProvider(PlatformMetricsProvider.class);
        AnalyticsProperties properties = new AnalyticsProperties();
        properties.setCarbonKgPerOrder(new BigDecimal("2.50"));

        var result = new AnalyticsServiceImpl(mapper, providerLookup, properties)
                .overview(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2));

        assertFalse(result.metricsAvailable());
        assertEquals(0, result.completedOrderCount());
        assertEquals("0.00", result.completedTradeAmount());
        assertEquals("5.00", result.membershipRevenue());
        assertEquals(1, result.membershipOrderCount());
        assertTrue(result.hotCategories().isEmpty());
        assertEquals("0.00", result.carbonSavedKg());
    }

    @Test
    void limitsHotCategoriesToFiveAfterSortingAndTieBreak() {
        MembershipOrderMapper mapper = mock(MembershipOrderMapper.class);
        when(mapper.sumPaidAmount(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(BigDecimal.ZERO);
        when(mapper.countPaid(any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(0L);
        PlatformMetricsProvider provider = new PlatformMetricsProvider() {
            @Override
            public TradeMetrics tradeMetrics(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
                return TradeMetrics.empty();
            }

            @Override
            public List<HotCategory> hotCategories(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
                return List.of(
                        new HotCategory("1", "B", 2, new BigDecimal("20.00")),
                        new HotCategory("2", "A", 2, new BigDecimal("21.00")),
                        new HotCategory("3", "C", 4, new BigDecimal("40.00")),
                        new HotCategory("4", "D", 1, new BigDecimal("10.00")),
                        new HotCategory("5", "E", 3, new BigDecimal("30.00")),
                        new HotCategory("6", "F", 2, new BigDecimal("22.00")));
            }
        };
        ObjectProvider<PlatformMetricsProvider> providerLookup =
                new StaticListableBeanFactory(Map.of("provider", provider))
                        .getBeanProvider(PlatformMetricsProvider.class);

        var result = new AnalyticsServiceImpl(mapper, providerLookup, new AnalyticsProperties())
                .overview(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

        assertEquals(5, result.hotCategories().size());
        assertEquals(List.of("C", "E", "A", "B", "F"),
                result.hotCategories().stream().map(c -> c.categoryName()).toList());
    }

    @Test
    void defaultsToLastThirtyDaysIncludingToday() {
        MembershipOrderMapper mapper = mock(MembershipOrderMapper.class);
        when(mapper.sumPaidAmount(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(BigDecimal.ZERO);
        when(mapper.countPaid(any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(0L);
        ObjectProvider<PlatformMetricsProvider> providerLookup =
                new StaticListableBeanFactory().getBeanProvider(PlatformMetricsProvider.class);
        LocalDate today = LocalDate.now(TimeUtils.ZONE);

        var result = new AnalyticsServiceImpl(mapper, providerLookup, new AnalyticsProperties())
                .overview(null, null);

        assertEquals(today.minusDays(29).toString(), result.from());
        assertEquals(today.toString(), result.to());
        assertFalse(result.metricsAvailable());
    }
}
