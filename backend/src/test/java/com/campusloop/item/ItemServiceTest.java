package com.campusloop.item;

import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.dto.ItemUpsertRequest;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemImageMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.item.service.ItemService;
import com.campusloop.item.service.impl.ItemServiceImpl;
import com.campusloop.membership.api.MembershipQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ItemService 核心规则单测：归属校验、状态机、字段/价格校验、会员校验、富文本清洗。
 * Mapper 与会员服务全部 Mock，不依赖数据库。
 */
class ItemServiceTest {

    private ItemMapper itemMapper;
    private ItemImageMapper imageMapper;
    private ItemCategoryMapper categoryMapper;
    private MembershipQueryService membershipQueryService;
    private ItemService itemService;

    @BeforeEach
    void setUp() {
        itemMapper = mock(ItemMapper.class);
        imageMapper = mock(ItemImageMapper.class);
        categoryMapper = mock(ItemCategoryMapper.class);
        membershipQueryService = mock(MembershipQueryService.class);
        itemService = new ItemServiceImpl(itemMapper, imageMapper, categoryMapper, membershipQueryService);

        ItemCategory category = new ItemCategory();
        category.setId(1L);
        category.setName("图书教材");
        when(categoryMapper.selectById(1L)).thenReturn(category);
        when(categoryMapper.selectAllOrdered()).thenReturn(List.of(category));
    }

    private ItemUpsertRequest validRequest() {
        return new ItemUpsertRequest(
                1L, "高等数学教材", "少量笔记",
                "<p>成色良好</p>", "25.00", "GOOD",
                List.of("/uploads/2026/12/a.jpg"));
    }

    @Test
    void createRejectsNonMerchant() {
        assertThatThrownBy(() -> itemService.createItem(2L, "USER", validRequest()))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
        verify(itemMapper, never()).insert(any(Item.class));
    }

    @Test
    void createRejectsInactiveMember() {
        when(membershipQueryService.isActive(2L)).thenReturn(false);
        assertThatThrownBy(() -> itemService.createItem(2L, "MERCHANT", validRequest()))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
        verify(itemMapper, never()).insert(any(Item.class));
    }

    @Test
    void createRejectsPriceOutOfRange() {
        when(membershipQueryService.isActive(2L)).thenReturn(true);
        ItemUpsertRequest bad = new ItemUpsertRequest(1L, "标题", null, "描述", "120000.00", "GOOD",
                List.of("/uploads/a.jpg"));
        assertThatThrownBy(() -> itemService.createItem(2L, "MERCHANT", bad))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(400));
    }

    @Test
    void createRejectsMissingImages() {
        when(membershipQueryService.isActive(2L)).thenReturn(true);
        ItemUpsertRequest noImage = new ItemUpsertRequest(1L, "标题", null, "描述", "25.00", "GOOD", List.of());
        assertThatThrownBy(() -> itemService.createItem(2L, "MERCHANT", noImage))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(400));
    }

    @Test
    void updateRejectsNotOwner() {
        Item item = new Item();
        item.setId(5L);
        item.setSellerId(99L);
        item.setStatus(ItemStatus.ON_SALE.name());
        when(itemMapper.selectById(5L)).thenReturn(item);

        assertThatThrownBy(() -> itemService.updateItem(2L, 5L, validRequest()))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
    }

    @Test
    void updateRejectsLockedOrSold() {
        for (String status : List.of(ItemStatus.LOCKED.name(), ItemStatus.SOLD.name())) {
            Item item = new Item();
            item.setId(6L);
            item.setSellerId(2L);
            item.setStatus(status);
            when(itemMapper.selectById(6L)).thenReturn(item);

            assertThatThrownBy(() -> itemService.updateItem(2L, 6L, validRequest()))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
        }
    }

    @Test
    void changeShelfRejectsLockedOrSold() {
        Item item = new Item();
        item.setId(7L);
        item.setSellerId(2L);
        item.setStatus(ItemStatus.SOLD.name());
        when(itemMapper.selectById(7L)).thenReturn(item);

        assertThatThrownBy(() -> itemService.changeShelf(2L, 7L, "OFF_SHELF"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
    }

    @Test
    void publicDetailHidesNonOnSale() {
        Item item = new Item();
        item.setId(8L);
        item.setStatus(ItemStatus.OFF_SHELF.name());
        when(itemMapper.selectById(8L)).thenReturn(item);

        assertThatThrownBy(() -> itemService.getPublicDetail(8L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(404));
    }

    @Test
    void sanitizesScriptInDescription() {
        when(membershipQueryService.isActive(2L)).thenReturn(true);
        ItemUpsertRequest req = new ItemUpsertRequest(1L, "标题", null,
                "<p>正常描述</p><script>alert(1)</script><img src=x onerror=alert(2)>",
                "25.00", "GOOD", List.of("/uploads/a.jpg"));
        when(itemMapper.insert(any(Item.class))).thenAnswer(inv -> {
            Item saved = inv.getArgument(0);
            saved.setId(10L);
            return 1;
        });
        when(imageMapper.selectByItemId(10L)).thenReturn(List.of());

        var view = itemService.createItem(2L, "MERCHANT", req);
        assertThat(view.descriptionHtml()).doesNotContain("<script");
        assertThat(view.descriptionHtml()).doesNotContain("onerror");
    }

    @Test
    void priceParsedToTwoDecimals() {
        when(membershipQueryService.isActive(2L)).thenReturn(true);
        ItemUpsertRequest req = new ItemUpsertRequest(1L, "标题", null, "描述", "25.1", "GOOD",
                List.of("/uploads/a.jpg"));
        when(itemMapper.insert(any(Item.class))).thenAnswer(inv -> {
            Item saved = inv.getArgument(0);
            saved.setId(11L);
            return 1;
        });
        when(imageMapper.selectByItemId(11L)).thenReturn(List.of());

        var view = itemService.createItem(2L, "MERCHANT", req);
        assertThat(view.price()).isEqualTo("25.10");
        assertThat(new BigDecimal(view.price())).isEqualByComparingTo("25.10");
    }
}
