package com.campusloop.analytics.config;

import jakarta.validation.constraints.DecimalMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * 运营统计的可配置假设值。碳排放系数为课程演示假设，不代表真实计量结论。
 */
@Validated
@Component
@ConfigurationProperties(prefix = "campus-loop.analytics")
public class AnalyticsProperties {

    @DecimalMin(value = "0.00", message = "碳减排系数不能为负数")
    private BigDecimal carbonKgPerOrder = new BigDecimal("2.50");

    public BigDecimal getCarbonKgPerOrder() {
        return carbonKgPerOrder;
    }

    public void setCarbonKgPerOrder(BigDecimal carbonKgPerOrder) {
        this.carbonKgPerOrder = carbonKgPerOrder;
    }
}
