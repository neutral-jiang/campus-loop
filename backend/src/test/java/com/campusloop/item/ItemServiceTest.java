package com.campusloop.item;

import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.OrderItemSnapshot;
import com.campusloop.item.dto.ItemUpsertRequest;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.entity.ItemImage;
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

        assertThatThrownBy(() -> itemService.updateItem(2L, "MERCHANT", 5L, validRequest()))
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

            assertThatThrownBy(() -> itemService.updateItem(2L, "MERCHANT", 6L, validRequest()))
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

        assertThatThrownBy(() -> itemService.changeShelf(2L, "MERCHANT", 7L, "OFF_SHELF"))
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

    @Test
    void getBriefReturnsCrossDomainSummaryWithFirstImage() {
        Item item = item(12L, 2L, ItemStatus.LOCKED, "25.10");
        when(itemMapper.selectById(12L)).thenReturn(item);
        when(imageMapper.selectByItemId(12L)).thenReturn(List.of(
                image(12L, "/uploads/cover.jpg"), image(12L, "/uploads/second.jpg")));

        ItemBrief brief = ((ItemServiceImpl) itemService).getBrief(12L);

        assertThat(brief.id()).isEqualTo(12L);
        assertThat(brief.itemId()).isEqualTo(12L);
        assertThat(brief.sellerId()).isEqualTo(2L);
        assertThat(brief.title()).isEqualTo("高等数学教材");
        assertThat(brief.price()).isEqualByComparingTo("25.10");
        assertThat(brief.coverUrl()).isEqualTo("/uploads/cover.jpg");
        assertThat(brief.categoryId()).isEqualTo(1L);
        assertThat(brief.categoryName()).isEqualTo("图书教材");
        assertThat(brief.status()).isEqualTo("LOCKED");
    }

    @Test
    void getBriefReturnsNullForMissingItem() {
        when(itemMapper.selectById(99L)).thenReturn(null);

        assertThat(((ItemServiceImpl) itemService).getBrief(99L)).isNull();
        assertThat(((ItemServiceImpl) itemService).getBrief(null)).isNull();
    }

    @Test
    void getBriefStillReturnsNonOnSaleItemForExistingConversation() {
        when(itemMapper.selectById(13L)).thenReturn(item(13L, 2L, ItemStatus.OFF_SHELF, "8.00"));
        when(imageMapper.selectByItemId(13L)).thenReturn(List.of());

        ItemBrief brief = ((ItemServiceImpl) itemService).getBrief(13L);

        assertThat(brief.status()).isEqualTo("OFF_SHELF");
        assertThat(brief.coverUrl()).isNull();
    }

    @Test
    void lockForOrderReturnsImmutableSnapshotForOrder() {
        Item locked = item(14L, 2L, ItemStatus.LOCKED, "25.10");
        when(itemMapper.update(any(), any())).thenReturn(1);
        when(itemMapper.selectById(14L)).thenReturn(locked);
        when(imageMapper.selectByItemId(14L)).thenReturn(List.of(image(14L, "/uploads/cover.jpg")));

        OrderItemSnapshot snapshot = ((ItemServiceImpl) itemService).lockForOrder(14L);

        assertThat(snapshot.itemId()).isEqualTo(14L);
        assertThat(snapshot.sellerId()).isEqualTo(2L);
        assertThat(snapshot.title()).isEqualTo("高等数学教材");
        assertThat(snapshot.price()).isEqualByComparingTo("25.10");
        assertThat(snapshot.coverUrl()).isEqualTo("/uploads/cover.jpg");
        assertThat(snapshot.categoryId()).isEqualTo(1L);
        assertThat(snapshot.categoryName()).isEqualTo("图书教材");
    }

    @Test
    void lockForOrderReturns404WhenMissingAnd409WhenNotOnSale() {
        when(itemMapper.update(any(), any())).thenReturn(0);
        when(itemMapper.selectById(15L)).thenReturn(null);
        assertThatThrownBy(() -> ((ItemServiceImpl) itemService).lockForOrder(15L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(404));

        when(itemMapper.selectById(16L)).thenReturn(item(16L, 2L, ItemStatus.LOCKED, "10.00"));
        assertThatThrownBy(() -> ((ItemServiceImpl) itemService).lockForOrder(16L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
    }

    @Test
    void releaseAndSoldRejectInvalidSourceStateWith409() {
        when(itemMapper.update(any(), any())).thenReturn(0);

        assertThatThrownBy(() -> ((ItemServiceImpl) itemService).releaseFromOrder(17L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
        assertThatThrownBy(() -> ((ItemServiceImpl) itemService).markSoldFromOrder(17L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(409));
    }

    @Test
    void releaseAndSoldSucceedOnConditionalUpdate() {
        when(itemMapper.update(any(), any())).thenReturn(1);

        ((ItemServiceImpl) itemService).releaseFromOrder(18L);
        ((ItemServiceImpl) itemService).markSoldFromOrder(18L);

        verify(itemMapper, org.mockito.Mockito.times(2)).update(any(), any());
    }

    @Test
    void updateRequiresActiveMembershipAndDoesNotWriteWhenForbidden() {
        when(itemMapper.selectById(19L)).thenReturn(item(19L, 2L, ItemStatus.ON_SALE, "10.00"));
        when(membershipQueryService.isActive(2L)).thenReturn(false);

        assertThatThrownBy(() -> itemService.updateItem(2L, "MERCHANT", 19L, validRequest()))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
        verify(itemMapper, never()).update(any(), any());
        verify(itemMapper, never()).updateById(any(Item.class));
    }

    @Test
    void updateUsesConditionalWriteAndKeepsStatusOwnedByOrderFlow() {
        when(itemMapper.selectById(20L)).thenReturn(item(20L, 2L, ItemStatus.ON_SALE, "10.00"));
        when(membershipQueryService.isActive(2L)).thenReturn(true);
        when(itemMapper.update(any(), any())).thenReturn(1);

        var view = itemService.updateItem(2L, "MERCHANT", 20L, validRequest());

        assertThat(view.title()).isEqualTo("高等数学教材");
        assertThat(view.status()).isEqualTo("ON_SALE");
        verify(itemMapper).update(any(), any());
        verify(itemMapper, never()).updateById(any(Item.class));
    }

    @Test
    void relistRequiresActiveMembershipButOffShelfDoesNot() {
        when(itemMapper.selectById(21L)).thenReturn(item(21L, 2L, ItemStatus.OFF_SHELF, "10.00"));
        when(membershipQueryService.isActive(2L)).thenReturn(false);
        assertThatThrownBy(() -> itemService.changeShelf(2L, "MERCHANT", 21L, "ON_SALE"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));

        when(itemMapper.selectById(22L)).thenReturn(item(22L, 2L, ItemStatus.ON_SALE, "10.00"));
        when(itemMapper.update(any(), any())).thenReturn(1);
        var view = itemService.changeShelf(2L, "MERCHANT", 22L, "OFF_SHELF");
        assertThat(view.status()).isEqualTo("OFF_SHELF");
    }

    @Test
    void createRejectsForeignOrDuplicateImageUrls() {
        when(membershipQueryService.isActive(2L)).thenReturn(true);
        ItemUpsertRequest external = new ItemUpsertRequest(1L, "标题", null, "描述", "25.00", "GOOD",
                List.of("https://evil.example/a.jpg"));
        assertThatThrownBy(() -> itemService.createItem(2L, "MERCHANT", external))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(400));

        ItemUpsertRequest duplicate = new ItemUpsertRequest(1L, "标题", null, "描述", "25.00", "GOOD",
                List.of("/uploads/a.jpg", "/uploads/a.jpg"));
        assertThatThrownBy(() -> itemService.createItem(2L, "MERCHANT", duplicate))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(400));
    }

    private Item item(Long id, Long sellerId, ItemStatus status, String price) {
        Item item = new Item();
        item.setId(id);
        item.setSellerId(sellerId);
        item.setCategoryId(1L);
        item.setTitle("高等数学教材");
        item.setPrice(new BigDecimal(price));
        item.setStatus(status.name());
        return item;
    }

    private ItemImage image(Long itemId, String url) {
        ItemImage image = new ItemImage();
        image.setItemId(itemId);
        image.setImageUrl(url);
        return image;
    }
}
