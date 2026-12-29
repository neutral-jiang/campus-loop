package com.campusloop.review.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.util.HtmlSanitizer;
import com.campusloop.order.api.OrderQueryService;
import com.campusloop.order.api.ReviewableOrder;
import com.campusloop.review.dto.ReviewSubmitRequest;
import com.campusloop.review.entity.Review;
import com.campusloop.review.mapper.ReviewMapper;
import com.campusloop.review.service.ReviewService;
import com.campusloop.review.vo.RatingSummary;
import com.campusloop.review.vo.ReviewView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ReviewServiceImpl implements ReviewService {

    private static final int CONTENT_MAX = 500;

    private final ReviewMapper reviewMapper;
    private final OrderQueryService orderQueryService;

    public ReviewServiceImpl(ReviewMapper reviewMapper, OrderQueryService orderQueryService) {
        this.reviewMapper = reviewMapper;
        this.orderQueryService = orderQueryService;
    }

    @Override
    @Transactional
    public ReviewView submitReview(Long buyerId, ReviewSubmitRequest request) {
        if (buyerId == null) {
            throw BusinessException.unauthorized("当前登录用户缺失");
        }
        if (request.orderId() == null) {
            throw BusinessException.badRequest("订单 ID 不能为空");
        }
        if (request.rating() == null || request.rating() < 1 || request.rating() > 5) {
            throw BusinessException.badRequest("评分须为 1-5 星");
        }
        String content = normalizeContent(request.content());
        if (content.length() > CONTENT_MAX) {
            throw BusinessException.badRequest("评价文字不超过 500 字");
        }

        // 资格校验（买家本人 + 订单已完成）委托订单域；错误语义由订单域抛出。
        ReviewableOrder order = orderQueryService.getReviewableOrder(request.orderId(), buyerId);

        // 一单一评：先查重复；并发场景下由 uk_review_order 唯一约束兜底。
        Long existing = reviewMapper.selectCount(
                new LambdaQueryWrapper<Review>().eq(Review::getOrderId, order.orderId()));
        if (existing != null && existing > 0) {
            throw BusinessException.conflict("该订单已评价，不可重复提交");
        }

        LocalDateTime now = TimeUtils.now();
        Review review = new Review();
        review.setOrderId(order.orderId());
        review.setItemId(order.itemId());
        review.setReviewerId(buyerId);
        review.setSellerId(order.sellerId());
        review.setRating(request.rating());
        review.setContent(content);
        review.setCreatedAt(now);
        review.setUpdatedAt(now);
        try {
            reviewMapper.insert(review);
        } catch (RuntimeException e) {
            // 唯一约束冲突（并发重复提交）映射为 409。
            String msg = e.getMessage();
            if (msg != null && (msg.contains("uk_review_order") || msg.contains("Duplicate"))) {
                throw BusinessException.conflict("该订单已评价，不可重复提交");
            }
            throw e;
        }
        return ReviewView.from(review);
    }

    @Override
    public PageResult<ReviewView> listByItem(Long itemId, Integer page, Integer pageSize) {
        if (itemId == null) {
            throw BusinessException.badRequest("商品 ID 不能为空");
        }
        PageQuery query = PageQuery.of(page, pageSize);
        LambdaQueryWrapper<Review> wrapper = new LambdaQueryWrapper<Review>()
                .eq(Review::getItemId, itemId)
                .orderByDesc(Review::getCreatedAt).orderByDesc(Review::getId);
        Page<Review> result = reviewMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(toViews(result.getRecords()), result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    public PageResult<ReviewView> listBySeller(Long sellerId, Integer page, Integer pageSize) {
        if (sellerId == null) {
            throw BusinessException.badRequest("商家 ID 不能为空");
        }
        PageQuery query = PageQuery.of(page, pageSize);
        LambdaQueryWrapper<Review> wrapper = new LambdaQueryWrapper<Review>()
                .eq(Review::getSellerId, sellerId)
                .orderByDesc(Review::getCreatedAt).orderByDesc(Review::getId);
        Page<Review> result = reviewMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(toViews(result.getRecords()), result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    public RatingSummary summaryBySeller(Long sellerId) {
        if (sellerId == null) {
            throw BusinessException.badRequest("商家 ID 不能为空");
        }
        List<Review> reviews = reviewMapper.selectList(
                new LambdaQueryWrapper<Review>().eq(Review::getSellerId, sellerId));
        if (reviews.isEmpty()) {
            return RatingSummary.of(0, BigDecimal.ZERO);
        }
        BigDecimal sum = reviews.stream()
                .map(r -> BigDecimal.valueOf(r.getRating()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return RatingSummary.of(reviews.size(), sum);
    }

    private List<ReviewView> toViews(List<Review> records) {
        return records.stream().map(ReviewView::from).toList();
    }

    private String normalizeContent(String content) {
        if (content == null) {
            return "";
        }
        String cleaned = HtmlSanitizer.sanitize(content).trim();
        return cleaned;
    }
}
