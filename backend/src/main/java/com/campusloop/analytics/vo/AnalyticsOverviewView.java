package com.campusloop.analytics.vo;

import java.util.List;

public record AnalyticsOverviewView(
        String from,
        String to,
        long completedOrderCount,
        String completedTradeAmount,
        String membershipRevenue,
        long membershipOrderCount,
        List<HotCategoryView> hotCategories,
        String carbonSavedKg,
        String carbonAssumption,
        boolean metricsAvailable) {
}
