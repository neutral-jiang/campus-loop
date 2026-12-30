package com.campusloop.review.service;

import com.campusloop.common.api.PageResult;
import com.campusloop.review.dto.ReviewSubmitRequest;
import com.campusloop.review.vo.ReputationView;
import com.campusloop.review.vo.ReviewView;
import com.campusloop.review.vo.ReviewableOrderView;

import java.util.List;

/**
 * B 域评价与信誉业务接口。
 * 资格校验通过订单域 OrderQueryService 完成，评价域不复制订单状态机、不写订单表。
 */
public interface ReviewService {

    /** 买家：对本人已完成订单提交评价（一单一评，重复 409） */
    ReviewView submitReview(Long buyerId, ReviewSubmitRequest request);

    /** 买家：本人已完成订单及评价状态，供评价入口展示 */
    List<ReviewableOrderView> listReviewableOrders(Long buyerId);

    /** 公开：按商品列出评价，按创建时间倒序分页 */
    PageResult<ReviewView> listByItem(Long itemId, Integer page, Integer pageSize);

    /** 公开：按商家列出评价，按创建时间倒序分页 */
    PageResult<ReviewView> listBySeller(Long sellerId, Integer page, Integer pageSize);

    /** 公开：商家信誉汇总（平均分 1 位小数 + 评价数；无评价平均分 null、数量 0） */
    ReputationView summaryBySeller(Long sellerId);
}
