package com.campusloop.item.vo;

import com.campusloop.common.util.MoneyUtils;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemImage;

import java.util.List;

/**
 * 商品详情视图。金额对外为两位小数字符串；ID 为字符串避免 JS 精度问题。
 */
public record ItemView(
        String id,
        String sellerId,
        Long categoryId,
        String categoryName,
        String title,
        String summary,
        String descriptionHtml,
        String price,
        String conditionLevel,
        String status,
        Integer viewCount,
        String createdAt,
        List<ItemImageView> images) {

    public static ItemView from(Item item, String categoryName, List<ItemImage> images) {
        List<ItemImageView> imageViews = images == null ? List.of()
                : images.stream().map(ItemImageView::from).toList();
        return new ItemView(
                String.valueOf(item.getId()),
                String.valueOf(item.getSellerId()),
                item.getCategoryId(),
                categoryName,
                item.getTitle(),
                item.getSummary(),
                item.getDescription(),
                MoneyUtils.format(item.getPrice()),
                item.getConditionLevel(),
                item.getStatus(),
                item.getViewCount(),
                TimeUtils.format(item.getCreatedAt()),
                imageViews);
    }
}
