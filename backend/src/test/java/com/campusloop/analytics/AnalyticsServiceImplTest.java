package com.campusloop.analytics;

import com.campusloop.analytics.api.HotCategory;
import com.campusloop.analytics.api.PlatformMetricsProvider;
import com.campusloop.analytics.api.TradeMetrics;
import com.campusloop.analytics.config.AnalyticsProperties;
import com.campusloop.analytics.service.impl.AnalyticsServiceImpl;
import com.campusloop.common.exception.BusinessException;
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
                .thenReturn(new BigDecimal("99.00"));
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
        assertEquals("99.00", result.membershipRevenue());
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
}
