package com.campusloop.analytics.service.impl;

import com.campusloop.analytics.api.HotCategory;
import com.campusloop.analytics.api.PlatformMetricsProvider;
import com.campusloop.analytics.api.TradeMetrics;
import com.campusloop.analytics.config.AnalyticsProperties;
import com.campusloop.analytics.service.AnalyticsService;
import com.campusloop.analytics.vo.AnalyticsOverviewView;
import com.campusloop.analytics.vo.HotCategoryView;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.MoneyUtils;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AnalyticsServiceImpl implements AnalyticsService {

    private static final int HOT_CATEGORY_LIMIT = 5;

    private final MembershipOrderMapper membershipOrderMapper;
    private final ObjectProvider<PlatformMetricsProvider> metricsProvider;
    private final AnalyticsProperties analyticsProperties;

    public AnalyticsServiceImpl(MembershipOrderMapper membershipOrderMapper,
                                ObjectProvider<PlatformMetricsProvider> metricsProvider,
                                AnalyticsProperties analyticsProperties) {
        this.membershipOrderMapper = membershipOrderMapper;
        this.metricsProvider = metricsProvider;
        this.analyticsProperties = analyticsProperties;
    }

    @Override
    public AnalyticsOverviewView overview(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(TimeUtils.ZONE);
        LocalDate normalizedTo = to == null ? today : to;
        LocalDate normalizedFrom = from == null ? normalizedTo.minusDays(29) : from;
        if (normalizedFrom.isAfter(normalizedTo)) {
            throw BusinessException.badRequest("统计开始日期不能晚于结束日期");
        }

        LocalDateTime fromTime = normalizedFrom.atStartOfDay();
        LocalDateTime toTime = normalizedTo.plusDays(1).atStartOfDay();

        BigDecimal membershipRevenue = membershipOrderMapper.sumPaidAmount(fromTime, toTime);
        long membershipOrders = membershipOrderMapper.countPaid(fromTime, toTime);

        PlatformMetricsProvider provider = metricsProvider.getIfUnique();
        boolean metricsAvailable = provider != null;
        TradeMetrics tradeMetrics = metricsAvailable
                ? provider.tradeMetrics(fromTime, toTime)
                : TradeMetrics.empty();
        if (tradeMetrics == null) {
            tradeMetrics = TradeMetrics.empty();
        }
        List<HotCategory> categories = metricsAvailable
                ? provider.hotCategories(fromTime, toTime)
                : List.of();
        List<HotCategoryView> hotCategories = categories == null ? List.of() : categories.stream()
                .sorted(Comparator.comparingLong(HotCategory::orderCount).reversed()
                        .thenComparing(HotCategory::categoryName, Comparator.nullsLast(String::compareTo)))
                .limit(HOT_CATEGORY_LIMIT)
                .map(HotCategoryView::from)
                .toList();

        BigDecimal carbonKg = BigDecimal.valueOf(tradeMetrics.completedOrderCount())
                .multiply(analyticsProperties.getCarbonKgPerOrder() == null
                        ? BigDecimal.ZERO : analyticsProperties.getCarbonKgPerOrder());

        return new AnalyticsOverviewView(
                normalizedFrom.toString(),
                normalizedTo.toString(),
                tradeMetrics.completedOrderCount(),
                MoneyUtils.format(tradeMetrics.completedTradeAmount()),
                MoneyUtils.format(membershipRevenue),
                membershipOrders,
                hotCategories,
                carbonKg.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                "按已完成订单数 × " + MoneyUtils.format(analyticsProperties.getCarbonKgPerOrder())
                        + " kg/单估算；系数为课程演示假设，非真实计量结论",
                metricsAvailable);
    }
}
