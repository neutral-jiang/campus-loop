package com.campusloop.item.vo;

import com.campusloop.item.entity.ItemImage;

/**
 * 商品图片视图。
 */
public record ItemImageView(Long id, String url, Integer sortOrder) {

    public static ItemImageView from(ItemImage image) {
        return new ItemImageView(image.getId(), image.getImageUrl(), image.getSortOrder());
    }
}
