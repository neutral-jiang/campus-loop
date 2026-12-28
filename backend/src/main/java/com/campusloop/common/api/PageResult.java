package com.campusloop.common.api;

import java.util.List;

/**
 * 统一分页响应结构。
 */
public record PageResult<T>(List<T> items, long total, long page, long pageSize) {

    public PageResult {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static <T> PageResult<T> of(List<T> items, long total, long page, long pageSize) {
        return new PageResult<>(items, total, page, pageSize);
    }

    public static <T> PageResult<T> empty(long page, long pageSize) {
        return new PageResult<>(List.of(), 0, page, pageSize);
    }
}
