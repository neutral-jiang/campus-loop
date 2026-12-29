package com.campusloop.item.vo;

import com.campusloop.item.entity.ItemCategory;

/**
 * 商品分类视图。
 */
public record CategoryView(Long id, String name, String icon, Integer sortOrder) {

    public static CategoryView from(ItemCategory category) {
        return new CategoryView(category.getId(), category.getName(), category.getIcon(), category.getSortOrder());
    }
}
