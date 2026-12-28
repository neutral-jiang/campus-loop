package com.campusloop.common.util;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * 全项目统一使用 Asia/Shanghai 时区和 yyyy-MM-dd HH:mm:ss 格式。
 */
public final class TimeUtils {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private TimeUtils() {
    }

    public static LocalDateTime now() {
        // 数据库统一使用 DATETIME（秒精度）；先截断，避免响应值与应用内计算值、
        // MySQL 四舍五入入库值之间出现 1 秒偏差。
        return LocalDateTime.now(ZONE).truncatedTo(ChronoUnit.SECONDS);
    }

    public static String format(LocalDateTime value) {
        return value == null ? null : FORMATTER.format(value);
    }
}
