package com.campusloop.review;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.order.api.OrderQueryService;
import com.campusloop.order.api.ReviewableOrder;
import com.campusloop.review.dto.ReviewSubmitRequest;
import com.campusloop.review.entity.Review;
import com.campusloop.review.mapper.ReviewMapper;
import com.campusloop.review.service.impl.ReviewServiceImpl;
import com.campusloop.review.vo.RatingSummary;
import com.campusloop.review.vo.ReviewView;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReviewServiceTest {

    private final ReviewMapper reviewMapper = mock(ReviewMapper.class);
    private final OrderQueryService orderQueryService = mock(OrderQueryService.class);
    private final ReviewServiceImpl service = new ReviewServiceImpl(reviewMapper, orderQueryService);

    private ReviewableOrder completedOrder() {
        return new ReviewableOrder(10L, 202L, 303L);
    }

    @Test
    void submitsReviewForCompletedOrderOfBuyer() {
        when(orderQueryService.getReviewableOrder(10L, 101L)).thenReturn(completedOrder());
        when(reviewMapper.selectCount(any())).thenReturn(0L);

        ReviewSubmitRequest request = new ReviewSubmitRequest(10L, 5, "很好");
        ReviewView view = service.submitReview(101L, request);

        assertEquals("10", view.orderId());
        assertEquals("303", view.itemId());
        assertEquals("202", view.sellerId());
        assertEquals(5, view.rating());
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

        RatingSummary summary = service.summaryBySeller(202L);

        assertEquals(0, summary.reviewCount());
        assertNull(summary.averageRating());
    }

    @Test
    void summaryComputesAverageRoundedToOneDecimal() {
        Review r1 = review(202L, 5);
        Review r2 = review(202L, 3);
        Review r3 = review(202L, 4);
        when(reviewMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(r1, r2, r3));

        RatingSummary summary = service.summaryBySeller(202L);

        assertEquals(3, summary.reviewCount());
        assertEquals("4.0", summary.averageRating());
    }

    @Test
    void summaryRoundsHalfUpToOneDecimal() {
        Review r1 = review(202L, 5);
        Review r2 = review(202L, 4);
        when(reviewMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(r1, r2));

        RatingSummary summary = service.summaryBySeller(202L);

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
}
