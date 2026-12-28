package com.campusloop.common.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TimeUtilsTest {

    @Test
    void nowIsTruncatedToSecondsToMatchDatabaseDatetime() {
        LocalDateTime now = TimeUtils.now();
        assertEquals(0, now.getNano());
    }

    @Test
    void formatReturnsNullForNull() {
        assertNull(TimeUtils.format(null));
    }

    @Test
    void formatUsesProjectPattern() {
        assertEquals("2026-12-28 15:41:29",
                TimeUtils.format(LocalDateTime.of(2026, 12, 28, 15, 41, 29, 123_456_789)));
    }
}
