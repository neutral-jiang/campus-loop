package com.campusloop.common.api;

import com.campusloop.common.exception.BusinessException;

/**
 * 分页参数归一化：页码从 1 开始，默认 10 条，最大 100 条。
 */
public record PageQuery(int page, int pageSize) {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 100;

    public static PageQuery of(Integer page, Integer pageSize) {
        int normalizedPage = page == null ? DEFAULT_PAGE : page;
        int normalizedPageSize = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
        if (normalizedPage < 1) {
            throw BusinessException.badRequest("页码必须大于等于 1");
        }
        if (normalizedPageSize < 1 || normalizedPageSize > MAX_PAGE_SIZE) {
            throw BusinessException.badRequest("每页条数必须在 1 到 100 之间");
        }
        return new PageQuery(normalizedPage, normalizedPageSize);
    }
}
