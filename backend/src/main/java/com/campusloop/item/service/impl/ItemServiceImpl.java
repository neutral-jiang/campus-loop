package com.campusloop.item.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.api.ItemStateService;
import com.campusloop.item.dto.ItemUpsertRequest;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.entity.ItemImage;
import com.campusloop.item.enums.ConditionLevel;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemImageMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.item.service.ItemService;
import com.campusloop.item.util.HtmlSanitizer;
import com.campusloop.item.vo.CategoryView;
import com.campusloop.item.vo.ItemView;
import com.campusloop.membership.api.MembershipQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ItemServiceImpl implements ItemService, ItemStateService {

    private static final BigDecimal PRICE_MIN = new BigDecimal("0.01");
    private static final BigDecimal PRICE_MAX = new BigDecimal("99999.99");
    private static final int IMAGE_MIN = 1;
    private static final int IMAGE_MAX = 9;

    private final ItemMapper itemMapper;
    private final ItemImageMapper itemImageMapper;
    private final ItemCategoryMapper categoryMapper;
    private final MembershipQueryService membershipQueryService;

    public ItemServiceImpl(ItemMapper itemMapper,
                           ItemImageMapper itemImageMapper,
                           ItemCategoryMapper categoryMapper,
                           MembershipQueryService membershipQueryService) {
        this.itemMapper = itemMapper;
        this.itemImageMapper = itemImageMapper;
        this.categoryMapper = categoryMapper;
        this.membershipQueryService = membershipQueryService;
    }

    // ------------------------------------------------------------------ 公开端

    @Override
    public List<CategoryView> listCategories() {
        return categoryMapper.selectAllOrdered().stream().map(CategoryView::from).toList();
    }

    @Override
    public PageResult<ItemView> searchPublic(String keyword, Long categoryId, String minPrice, String maxPrice,
                                            Integer page, Integer pageSize) {
        PageQuery query = PageQuery.of(page, pageSize);
        BigDecimal min = parsePrice(minPrice);
        BigDecimal max = parsePrice(maxPrice);

        LambdaQueryWrapper<Item> wrapper = new LambdaQueryWrapper<Item>()
                .eq(Item::getStatus, ItemStatus.ON_SALE)
                .eq(categoryId != null, Item::getCategoryId, categoryId)
                .ge(min != null, Item::getPrice, min)
                .le(max != null, Item::getPrice, max)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(Item::getTitle, keyword)
                        .or()
                        .like(Item::getDescription, keyword));
        wrapper.orderByDesc(Item::getCreatedAt).orderByDesc(Item::getId);

        Page<Item> result = itemMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        List<ItemView> views = toViews(result.getRecords());
        return PageResult.of(views, result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    public ItemView getPublicDetail(Long itemId) {
        Item item = requireItem(itemId);
        // 公开端只可见在售；LOCKED/SOLD/OFF_SHELF 按不存在处理
        if (item.getStatus() != ItemStatus.ON_SALE.name()) {
            throw BusinessException.notFound("商品不存在或已不可用");
        }
        incrementView(item);
        return toView(item);
    }

    // ------------------------------------------------------------------ 商家端

    @Override
    public PageResult<ItemView> listMyItems(Long userId, String status, Integer page, Integer pageSize) {
        PageQuery query = PageQuery.of(page, pageSize);
        ItemStatus parsed = ItemStatus.of(status);
        LambdaQueryWrapper<Item> wrapper = new LambdaQueryWrapper<Item>()
                .eq(Item::getSellerId, userId)
                .eq(parsed != null, Item::getStatus, status)
                .orderByDesc(Item::getCreatedAt).orderByDesc(Item::getId);
        Page<Item> result = itemMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(toViews(result.getRecords()), result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    @Transactional
    public ItemView createItem(Long userId, String role, ItemUpsertRequest request) {
        if (!"MERCHANT".equals(role)) {
            throw BusinessException.forbidden("仅商家可发布商品");
        }
        if (!membershipQueryService.isActive(userId)) {
            throw BusinessException.forbidden("有效会员才可发布商品");
        }
        validateCategory(request.categoryId());
        validateImages(request.imageUrls());
        BigDecimal price = validatePrice(request.price());

        LocalDateTime now = LocalDateTime.now();
        Item item = new Item();
        item.setSellerId(userId);
        item.setCategoryId(request.categoryId());
        item.setTitle(request.title().trim());
        item.setSummary(request.summary() == null ? null : request.summary().trim());
        item.setDescription(HtmlSanitizer.sanitize(request.description()));
        item.setPrice(price);
        item.setConditionLevel(ConditionLevel.of(request.conditionLevel()).name());
        item.setStatus(ItemStatus.ON_SALE.name());
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);

        saveImages(item.getId(), request.imageUrls());
        return toView(item);
    }

    @Override
    @Transactional
    public ItemView updateItem(Long userId, Long itemId, ItemUpsertRequest request) {
        Item item = requireOwnedItem(userId, itemId);
        ItemStatus status = ItemStatus.of(item.getStatus());
        if (status == ItemStatus.LOCKED || status == ItemStatus.SOLD) {
            throw BusinessException.conflict("该商品当前状态不可编辑");
        }
        validateCategory(request.categoryId());
        validateImages(request.imageUrls());
        BigDecimal price = validatePrice(request.price());

        item.setCategoryId(request.categoryId());
        item.setTitle(request.title().trim());
        item.setSummary(request.summary() == null ? null : request.summary().trim());
        item.setDescription(HtmlSanitizer.sanitize(request.description()));
        item.setPrice(price);
        item.setConditionLevel(ConditionLevel.of(request.conditionLevel()).name());
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);

        // 替换图片：先删旧图再按新顺序保存
        itemImageMapper.delete(new LambdaQueryWrapper<ItemImage>().eq(ItemImage::getItemId, itemId));
        saveImages(itemId, request.imageUrls());
        return toView(item);
    }

    @Override
    @Transactional
    public ItemView changeShelf(Long userId, Long itemId, String targetStatus) {
        Item item = requireOwnedItem(userId, itemId);
        ItemStatus current = ItemStatus.of(item.getStatus());
        ItemStatus target = ItemStatus.of(targetStatus);
        if (current == ItemStatus.LOCKED || current == ItemStatus.SOLD) {
            throw BusinessException.conflict("该商品当前状态不可上下架");
        }
        if (target != ItemStatus.ON_SALE && target != ItemStatus.OFF_SHELF) {
            throw BusinessException.badRequest("仅支持上架或下架");
        }
        if (current == target) {
            return toView(item);
        }
        item.setStatus(target.name());
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);
        return toView(item);
    }

    // ------------------------------------------------------------------ 跨域状态联动（供订单域 #9）

    @Override
    @Transactional
    public boolean lockForOrder(Long itemId) {
        int rows = itemMapper.update(null,
                new LambdaUpdateWrapper<Item>()
                        .eq(Item::getId, itemId)
                        .eq(Item::getStatus, ItemStatus.ON_SALE.name())
                        .set(Item::getStatus, ItemStatus.LOCKED.name()));
        return rows > 0;
    }

    @Override
    @Transactional
    public boolean releaseToOnSale(Long itemId) {
        int rows = itemMapper.update(null,
                new LambdaUpdateWrapper<Item>()
                        .eq(Item::getId, itemId)
                        .eq(Item::getStatus, ItemStatus.LOCKED.name())
                        .set(Item::getStatus, ItemStatus.ON_SALE.name()));
        return rows > 0;
    }

    @Override
    @Transactional
    public boolean markSold(Long itemId) {
        int rows = itemMapper.update(null,
                new LambdaUpdateWrapper<Item>()
                        .eq(Item::getId, itemId)
                        .eq(Item::getStatus, ItemStatus.LOCKED.name())
                        .set(Item::getStatus, ItemStatus.SOLD.name()));
        return rows > 0;
    }

    // ------------------------------------------------------------------ 内部辅助

    private Item requireItem(Long itemId) {
        Item item = itemMapper.selectById(itemId);
        if (item == null) {
            throw BusinessException.notFound("商品不存在");
        }
        return item;
    }

    private Item requireOwnedItem(Long userId, Long itemId) {
        Item item = requireItem(itemId);
        if (!item.getSellerId().equals(userId)) {
            throw BusinessException.forbidden("无权操作他人商品");
        }
        return item;
    }

    private void validateCategory(Long categoryId) {
        if (categoryId == null) {
            throw BusinessException.badRequest("请选择分类");
        }
        ItemCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw BusinessException.badRequest("分类不存在");
        }
    }

    private void validateImages(List<String> imageUrls) {
        if (imageUrls == null || imageUrls.size() < IMAGE_MIN) {
            throw BusinessException.badRequest("至少上传 1 张图片");
        }
        if (imageUrls.size() > IMAGE_MAX) {
            throw BusinessException.badRequest("图片数量最多 9 张");
        }
    }

    private BigDecimal validatePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BusinessException.badRequest("价格不能为空");
        }
        BigDecimal price;
        try {
            price = new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            throw BusinessException.badRequest("价格格式不正确");
        }
        if (price.compareTo(PRICE_MIN) < 0 || price.compareTo(PRICE_MAX) > 0) {
            throw BusinessException.badRequest("价格须在 0.01 到 99999.99 元之间");
        }
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal parsePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            throw BusinessException.badRequest("价格区间格式不正确");
        }
    }

    private void saveImages(Long itemId, List<String> imageUrls) {
        int order = 0;
        for (String url : imageUrls) {
            if (url == null || url.isBlank()) {
                continue;
            }
            ItemImage image = new ItemImage();
            image.setItemId(itemId);
            image.setImageUrl(url.trim());
            image.setSortOrder(order++);
            LocalDateTime now = LocalDateTime.now();
            image.setCreatedAt(now);
            image.setUpdatedAt(now);
            itemImageMapper.insert(image);
        }
    }

    private void incrementView(Item item) {
        item.setViewCount(item.getViewCount() == null ? 1 : item.getViewCount() + 1);
        itemMapper.updateById(item);
    }

    private List<ItemView> toViews(List<Item> items) {
        Map<Long, String> categoryNames = categoryMapper.selectAllOrdered().stream()
                .collect(Collectors.toMap(ItemCategory::getId, ItemCategory::getName, (a, b) -> a));
        return items.stream()
                .map(item -> toView(item, categoryNames.get(item.getCategoryId())))
                .toList();
    }

    private ItemView toView(Item item) {
        String categoryName = null;
        if (item.getCategoryId() != null) {
            ItemCategory category = categoryMapper.selectById(item.getCategoryId());
            categoryName = category == null ? null : category.getName();
        }
        return toView(item, categoryName);
    }

    private ItemView toView(Item item, String categoryName) {
        List<ItemImage> images = itemImageMapper.selectByItemId(item.getId());
        return ItemView.from(item, categoryName, images);
    }
}
