package com.campusloop.item;

import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.item.api.ItemStateService;
import com.campusloop.item.api.OrderItemSnapshot;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.entity.ItemImage;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemImageMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.item.service.ItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * B 域提供给 C 域的真实跨域接口集成测试：真实 H2 表、真实 Service、同一事务。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ItemCoordinationIntegrationTest {

    @Autowired
    private ItemQueryService itemQueryService;
    @Autowired
    private ItemStateService itemStateService;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private ItemImageMapper imageMapper;
    @Autowired
    private ItemCategoryMapper categoryMapper;
    @Autowired
    private ItemService itemService;

    @BeforeEach
    void seed() {
        LocalDateTime now = LocalDateTime.now();
        ItemCategory category = new ItemCategory();
        category.setId(901L);
        category.setName("图书教材");
        category.setSortOrder(1);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        categoryMapper.insert(category);

        Item item = new Item();
        item.setId(910L);
        item.setSellerId(201L);
        item.setCategoryId(901L);
        item.setTitle("跨域协作测试商品");
        item.setDescription("<p>测试</p>");
        item.setPrice(new BigDecimal("25.10"));
        item.setConditionLevel("GOOD");
        item.setStatus(ItemStatus.ON_SALE.name());
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);

        ItemImage second = image(910L, "/uploads/second.jpg", 2, now);
        ItemImage cover = image(910L, "/uploads/cover.jpg", 1, now);
        imageMapper.insert(second);
        imageMapper.insert(cover);
    }

    @Test
    void getBriefReturnsCurrentItemAndLowestSortImage() {
        ItemBrief brief = itemQueryService.getBrief(910L);

        assertThat(brief).isNotNull();
        assertThat(brief.id()).isEqualTo(910L);
        assertThat(brief.sellerId()).isEqualTo(201L);
        assertThat(brief.title()).isEqualTo("跨域协作测试商品");
        assertThat(brief.price()).isEqualByComparingTo("25.10");
        assertThat(brief.coverUrl()).isEqualTo("/uploads/cover.jpg");
        assertThat(brief.categoryId()).isEqualTo(901L);
        assertThat(brief.categoryName()).isEqualTo("图书教材");
        assertThat(brief.status()).isEqualTo("ON_SALE");
        assertThat(itemQueryService.getBrief(999L)).isNull();
    }

    @Test
    void lockReturnsSnapshotThenReleaseAndSoldChangeActualRows() {
        OrderItemSnapshot snapshot = itemStateService.lockForOrder(910L);

        assertThat(snapshot.itemId()).isEqualTo(910L);
        assertThat(snapshot.sellerId()).isEqualTo(201L);
        assertThat(snapshot.title()).isEqualTo("跨域协作测试商品");
        assertThat(snapshot.price()).isEqualByComparingTo("25.10");
        assertThat(snapshot.coverUrl()).isEqualTo("/uploads/cover.jpg");
        assertThat(snapshot.categoryName()).isEqualTo("图书教材");
        assertThat(itemMapper.selectById(910L).getStatus()).isEqualTo(ItemStatus.LOCKED.name());

        itemStateService.releaseFromOrder(910L);
        assertThat(itemMapper.selectById(910L).getStatus()).isEqualTo(ItemStatus.ON_SALE.name());

        itemStateService.lockForOrder(910L);
        itemStateService.markSoldFromOrder(910L);
        assertThat(itemMapper.selectById(910L).getStatus()).isEqualTo(ItemStatus.SOLD.name());
    }

    @Test
    void lockRejectsMissingWith404AndNonOnSaleWith409() {
        assertThatThrownBy(() -> itemStateService.lockForOrder(999L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(404));

        Item item = itemMapper.selectById(910L);
        item.setStatus(ItemStatus.OFF_SHELF.name());
        itemMapper.updateById(item);
        assertThatThrownBy(() -> itemStateService.lockForOrder(910L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
        assertThat(itemMapper.selectById(910L).getStatus()).isEqualTo(ItemStatus.OFF_SHELF.name());
    }

    @Test
    void releaseAndSoldRejectWrongSourceStatesWithoutChangingRows() {
        assertThatThrownBy(() -> itemStateService.releaseFromOrder(910L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
        assertThatThrownBy(() -> itemStateService.markSoldFromOrder(910L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
        assertThat(itemMapper.selectById(910L).getStatus()).isEqualTo(ItemStatus.ON_SALE.name());
    }

    @Test
    void publicDetailIncrementsViewCountInTransactionWithoutChangingStatus() {
        var first = itemService.getPublicDetail(910L);
        var second = itemService.getPublicDetail(910L);

        assertThat(first.viewCount()).isEqualTo(1);
        assertThat(second.viewCount()).isEqualTo(2);
        assertThat(itemMapper.selectById(910L).getViewCount()).isEqualTo(2);
        assertThat(itemMapper.selectById(910L).getStatus()).isEqualTo(ItemStatus.ON_SALE.name());
    }

    private ItemImage image(Long itemId, String url, int sortOrder, LocalDateTime now) {
        ItemImage image = new ItemImage();
        image.setItemId(itemId);
        image.setImageUrl(url);
        image.setSortOrder(sortOrder);
        image.setCreatedAt(now);
        return image;
    }
}
