package com.campusloop.analytics.service;

import com.campusloop.analytics.vo.AnalyticsOverviewView;

import java.time.LocalDate;

public interface AnalyticsService {

    AnalyticsOverviewView overview(LocalDate from, LocalDate to);
}
