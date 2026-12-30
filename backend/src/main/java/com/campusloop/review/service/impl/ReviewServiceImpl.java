package com.campusloop.review.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.order.api.OrderQueryService;
import com.campusloop.order.api.ReviewableOrder;
import com.campusloop.review.dto.ReviewSubmitRequest;
import com.campusloop.review.entity.Review;
import com.campusloop.review.mapper.ReviewMapper;
import com.campusloop.review.service.ReviewService;
import com.campusloop.review.vo.ReputationView;
import com.campusloop.review.vo.ReviewView;
import com.campusloop.review.vo.ReviewableOrderView;
import com.campusloop.user.service.UserQueryService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class ReviewServiceImpl implements ReviewService {

    private static final int CONTENT_MAX = 500;

    private final ReviewMapper reviewMapper;
    private final OrderQueryService orderQueryService;
    private final UserQueryService userQueryService;
    private final ItemQueryService itemQueryService;

    public ReviewServiceImpl(ReviewMapper reviewMapper,
                             OrderQueryService orderQueryService,
                             UserQueryService userQueryService,
                             ItemQueryService itemQueryService) {
        this.reviewMapper = reviewMapper;
        this.orderQueryService = orderQueryService;
        this.userQueryService = userQueryService;
        this.itemQueryService = itemQueryService;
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
        } catch (DuplicateKeyException e) {
            // 一等约束异常由驱动翻译为 DuplicateKeyException，映射为 409。
            throw BusinessException.conflict("该订单已评价，不可重复提交");
        } catch (DataIntegrityViolationException e) {
            // 个别驱动/代理只给出 DataIntegrityViolationException，按 SQLState/约束名识别唯一冲突。
            if (isReviewOrderUniqueViolation(e)) {
                throw BusinessException.conflict("该订单已评价，不可重复提交");
            }
            throw e;
        }
        return ReviewView.from(review, nickname(buyerId));
    }

    private boolean isReviewOrderUniqueViolation(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof SQLException sql) {
                String state = sql.getSQLState();
                String message = sql.getMessage() == null ? "" : sql.getMessage().toLowerCase(Locale.ROOT);
                if ("23505".equals(state)
                        || "23000".equals(state) && message.contains("uk_review_order")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    @Override
    public List<ReviewableOrderView> listReviewableOrders(Long buyerId) {
        if (buyerId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        List<ReviewableOrder> orders = orderQueryService.listCompletedOrders(buyerId);
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Review> existingReviews = reviewMapper.selectList(
                new LambdaQueryWrapper<Review>()
                        .in(Review::getOrderId, orders.stream().map(ReviewableOrder::orderId).toList()));
        Map<Long, Review> reviewedByOrder = new HashMap<>();
        for (Review review : existingReviews) {
            reviewedByOrder.put(review.getOrderId(), review);
        }
        return orders.stream()
                .map(order -> {
                    ItemBrief item = itemQueryService.getBrief(order.itemId());
                    String sellerNickname = nickname(order.sellerId());
                    Review review = reviewedByOrder.get(order.orderId());
                    return ReviewableOrderView.of(order, item, sellerNickname,
                            review != null, review == null ? null : review.getId());
                })
                .toList();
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
    public ReputationView summaryBySeller(Long sellerId) {
        if (sellerId == null) {
            throw BusinessException.badRequest("商家 ID 不能为空");
        }
        List<Review> reviews = reviewMapper.selectList(
                new LambdaQueryWrapper<Review>().eq(Review::getSellerId, sellerId));
        BigDecimal sum = reviews.stream()
                .map(r -> BigDecimal.valueOf(r.getRating()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return ReputationView.of(sellerId, reviews.size(), sum);
    }

    private List<ReviewView> toViews(List<Review> records) {
        return records.stream()
                .map(review -> ReviewView.from(review, nickname(review.getReviewerId())))
                .toList();
    }

    private String nickname(Long userId) {
        UserQueryService.UserBrief brief = userQueryService.getBrief(userId);
        return brief == null ? null : brief.nickname();
    }

    private String normalizeContent(String content) {
        if (content == null) {
            return "";
        }
        // 评价文字是纯文本：原样保存并按文本展示，不把用户输入当 HTML 解析或消毒。
        return content.trim();
    }
}
