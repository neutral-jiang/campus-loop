package com.campusloop.review;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.order.api.OrderQueryService;
import com.campusloop.order.api.ReviewableOrder;
import com.campusloop.review.dto.ReviewSubmitRequest;
import com.campusloop.review.entity.Review;
import com.campusloop.review.mapper.ReviewMapper;
import com.campusloop.review.service.impl.ReviewServiceImpl;
import com.campusloop.review.vo.ReputationView;
import com.campusloop.review.vo.ReviewView;
import com.campusloop.review.vo.ReviewableOrderView;
import com.campusloop.user.service.UserQueryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReviewServiceTest {

    private final ReviewMapper reviewMapper = mock(ReviewMapper.class);
    private final OrderQueryService orderQueryService = mock(OrderQueryService.class);
    private final UserQueryService userQueryService = mock(UserQueryService.class);
    private final ItemQueryService itemQueryService = mock(ItemQueryService.class);
    private final ReviewServiceImpl service = new ReviewServiceImpl(
            reviewMapper, orderQueryService, userQueryService, itemQueryService);

    private ReviewableOrder completedOrder() {
        return new ReviewableOrder(10L, 202L, 303L);
    }

    @Test
    void submitsReviewForCompletedOrderOfBuyer() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(0L);
        when(userQueryService.getBrief(101L))
                .thenReturn(new UserQueryService.UserBrief(101L, "buyer", "买家昵称", "USER", "ACTIVE"));

        ReviewSubmitRequest request = new ReviewSubmitRequest(10L, 5, "很好");
        ReviewView view = service.submitReview(101L, request);

        assertEquals("10", view.orderId());
        assertEquals("303", view.itemId());
        assertEquals("202", view.sellerId());
        assertEquals(5, view.rating());
        assertEquals("买家昵称", view.buyerNickname());
        ArgumentCaptor<Review> captor = ArgumentCaptor.forClass(Review.class);
        verify(reviewMapper).insert(captor.capture());
        Review saved = captor.getValue();
        assertEquals(101L, saved.getReviewerId());
        assertEquals(202L, saved.getSellerId());
        assertEquals(303L, saved.getItemId());
    }

    @Test
    void rejectsMissingBuyerWith401() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitReview(null, new ReviewSubmitRequest(10L, 5, "好")));
        assertEquals(401, e.getCode());
        verify(orderQueryService, never()).getReviewableOrder(anyLong(), anyLong());
    }

    @Test
    void rejectsMissingOrderIdWith400() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitReview(101L, new ReviewSubmitRequest(null, 5, "好")));
        assertEquals(400, e.getCode());
    }

    @Test
    void rejectsRatingOutOfRangeWith400() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitReview(101L, new ReviewSubmitRequest(10L, 6, "好")));
        assertEquals(400, e.getCode());
        verify(orderQueryService, never()).getReviewableOrder(anyLong(), anyLong());
    }

    @Test
    void rejectsDuplicateReviewWith409() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(1L);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitReview(101L, new ReviewSubmitRequest(10L, 4, "好")));
        assertEquals(409, e.getCode());
        verify(reviewMapper, never()).insert(any(Review.class));
    }

    @Test
    void mapsDatabaseUniqueConstraintViolationTo409() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(0L);
        when(reviewMapper.insert(any(Review.class))).thenThrow(new DuplicateKeyException("uk_review_order"));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitReview(101L, new ReviewSubmitRequest(10L, 5, "好")));

        assertEquals(409, e.getCode());
    }

    @Test
    void mapsWrappedUniqueConstraintViolationTo409BySqlState() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(0L);
        when(reviewMapper.insert(any(Review.class))).thenThrow(new DataIntegrityViolationException(
                "insert failed", new SQLException("Unique index or primary key violation: UK_REVIEW_ORDER", "23505")));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitReview(101L, new ReviewSubmitRequest(10L, 5, "好")));

        assertEquals(409, e.getCode());
    }

    @Test
    void doesNotHideOtherDataIntegrityFailures() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(0L);
        when(reviewMapper.insert(any(Review.class))).thenThrow(
                new DataIntegrityViolationException("not null violation",
                        new SQLException("Column 'rating' cannot be null", "23502")));

        assertThrows(DataIntegrityViolationException.class,
                () -> service.submitReview(101L, new ReviewSubmitRequest(10L, 5, "好")));
    }

    @Test
    void storesReviewAsPlainTextWithoutInterpretingHtml() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(0L);
        String plainText = "<script>alert(1)</script> 正文 <b>加粗</b>";

        ReviewView view = service.submitReview(101L, new ReviewSubmitRequest(10L, 5, plainText));

        assertEquals(plainText, view.content());
        ArgumentCaptor<Review> captor = ArgumentCaptor.forClass(Review.class);
        verify(reviewMapper).insert(captor.capture());
        assertEquals(plainText, captor.getValue().getContent());
    }

    @Test
    void normalizesNullContentToEmptyString() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(0L);

        ReviewView view = service.submitReview(101L, new ReviewSubmitRequest(10L, 5, null));
        Review legacyNull = review(202L, 4);
        legacyNull.setContent(null);
        ReviewView fromLegacyNull = ReviewView.from(legacyNull, null);

        assertEquals("", view.content());
        assertEquals("", fromLegacyNull.content());
    }

    @Test
    void listsCompletedOrdersWithReviewedStatus() {
        ReviewableOrder second = new ReviewableOrder(11L, 202L, 304L);
        when(orderQueryService.listCompletedOrders(101L)).thenReturn(List.of(completedOrder(), second));
        Review existing = review(202L, 5);
        existing.setOrderId(10L);
        when(reviewMapper.selectList(any())).thenReturn(List.of(existing));
        when(itemQueryService.getBrief(303L)).thenReturn(item(303L, "商品一", "12.50"));
        when(itemQueryService.getBrief(304L)).thenReturn(item(304L, "商品二", "9.90"));
        when(userQueryService.getBrief(202L))
                .thenReturn(new UserQueryService.UserBrief(202L, "seller", "卖家昵称", "MERCHANT", "ACTIVE"));

        List<ReviewableOrderView> result = service.listReviewableOrders(101L);

        assertEquals(2, result.size());
        assertTrue(result.get(0).reviewed());
        assertEquals(String.valueOf(existing.getId()), result.get(0).reviewId());
        assertEquals("商品一", result.get(0).itemTitle());
        assertEquals("卖家昵称", result.get(0).sellerNickname());
        assertFalse(result.get(1).reviewed());
        assertEquals("304", result.get(1).itemId());
        assertEquals("9.90", result.get(1).price());
    }

    @Test
    void rejectsAnonymousReviewableOrderListing() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.listReviewableOrders(null));

        assertEquals(401, e.getCode());
    }

    @Test
    void delegatesEligibilityToOrderDomainForbiddenAndNotFound() {
        // 非买家 / 订单不存在 / 未完成：错误语义由订单域抛出，评价域不复制状态机。
        when(orderQueryService.getReviewableOrder(10L, 999L))
                .thenThrow(BusinessException.forbidden("仅订单买家可评价"));
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitReview(999L, new ReviewSubmitRequest(10L, 5, "好")));
        assertEquals(403, e.getCode());
    }

    @Test
    void summaryReturnsNullAverageAndZeroCountWhenNoReviews() {
        when(reviewMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        ReputationView summary = service.summaryBySeller(202L);

        assertEquals("202", summary.sellerId());
        assertEquals(0, summary.reviewCount());
        assertNull(summary.averageRating());
    }

    @Test
    void summaryComputesAverageRoundedToOneDecimal() {
        Review r1 = review(202L, 5);
        Review r2 = review(202L, 3);
        Review r3 = review(202L, 4);
        when(reviewMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(r1, r2, r3));

        ReputationView summary = service.summaryBySeller(202L);

        assertEquals(3, summary.reviewCount());
        assertEquals("4.0", summary.averageRating());
    }

    @Test
    void summaryRoundsHalfUpToOneDecimal() {
        Review r1 = review(202L, 5);
        Review r2 = review(202L, 4);
        when(reviewMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(r1, r2));

        ReputationView summary = service.summaryBySeller(202L);

        assertEquals(2, summary.reviewCount());
        assertEquals("4.5", summary.averageRating());
    }

    @Test
    void listBySellerRequiresSellerId() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.listBySeller(null, 1, 10));
        assertEquals(400, e.getCode());
    }

    @Test
    void listByItemRequiresItemId() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.listByItem(null, 1, 10));
        assertEquals(400, e.getCode());
    }

    private Review review(Long sellerId, int rating) {
        Review r = new Review();
        r.setId(System.nanoTime());
        r.setOrderId(System.nanoTime());
        r.setItemId(303L);
        r.setReviewerId(101L);
        r.setSellerId(sellerId);
        r.setRating(rating);
        r.setContent("好");
        return r;
    }

    private ItemBrief item(Long id, String title, String price) {
        return new ItemBrief(id, 202L, title, new BigDecimal(price), "/uploads/" + id + ".jpg",
                1L, "图书教材", "LOCKED");
    }
}
