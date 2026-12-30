package com.campusloop.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.item.api.ItemStateService;
import com.campusloop.item.api.OrderItemSnapshot;
import com.campusloop.membership.api.MembershipQueryService;
import com.campusloop.order.dto.OrderCreateRequest;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import com.campusloop.order.service.OrderService;
import com.campusloop.order.vo.OrderView;
import com.campusloop.user.service.UserQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/**
 * C 域订单主流程：会员下单锁单、商家确认/拒绝、买家取消/完成。
 * 商品状态只通过 B 域 ItemStateService 联动，会员资格只通过 D 域查询。
 */
@Service
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {

    private static final DateTimeFormatter ORDER_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final TradeOrderMapper tradeOrderMapper;
    private final ItemStateService itemStateService;
    private final ItemQueryService itemQueryService;
    private final MembershipQueryService membershipQueryService;
    private final UserQueryService userQueryService;

    public OrderServiceImpl(TradeOrderMapper tradeOrderMapper,
                            ItemStateService itemStateService,
                            ItemQueryService itemQueryService,
                            MembershipQueryService membershipQueryService,
                            UserQueryService userQueryService) {
        this.tradeOrderMapper = tradeOrderMapper;
        this.itemStateService = itemStateService;
        this.itemQueryService = itemQueryService;
        this.membershipQueryService = membershipQueryService;
        this.userQueryService = userQueryService;
    }

    @Override
    @Transactional
    public OrderView createOrder(Long userId, String role, OrderCreateRequest request) {
        requireLoggedIn(userId);
        requireRole(role, "USER", "仅普通用户可以创建订单");
        if (request == null || request.itemId() == null) {
            throw BusinessException.badRequest("商品 ID 不能为空");
        }
        if (!membershipQueryService.isActive(userId)) {
            throw BusinessException.forbidden("有效会员才可下单");
        }

        OrderItemSnapshot snapshot = itemStateService.lockForOrder(request.itemId());
        if (snapshot == null) {
            throw BusinessException.conflict("商品当前不可下单");
        }
        if (userId.equals(snapshot.sellerId())) {
            throw BusinessException.forbidden("不能购买自己发布的商品");
        }

        LocalDateTime now = TimeUtils.now();
        TradeOrder order = new TradeOrder();
        order.setOrderNo(nextOrderNo(now));
        order.setItemId(snapshot.itemId());
        order.setBuyerId(userId);
        order.setSellerId(snapshot.sellerId());
        order.setPrice(snapshot.price());
        order.setStatus(OrderStatus.PENDING_CONFIRM);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        tradeOrderMapper.insert(order);
        return toView(order);
    }

    @Override
    public PageResult<OrderView> listOrders(Long userId, String role, String status,
                                            Integer page, Integer pageSize) {
        requireLoggedIn(userId);
        if (!"USER".equals(role) && !"MERCHANT".equals(role)) {
            throw BusinessException.forbidden("无权查看订单");
        }
        PageQuery query = PageQuery.of(page, pageSize);
        OrderStatus parsedStatus = parseStatusOrNull(status);
        LambdaQueryWrapper<TradeOrder> wrapper = new LambdaQueryWrapper<TradeOrder>()
                .eq("USER".equals(role), TradeOrder::getBuyerId, userId)
                .eq("MERCHANT".equals(role), TradeOrder::getSellerId, userId)
                .eq(parsedStatus != null, TradeOrder::getStatus, parsedStatus)
                .orderByDesc(TradeOrder::getCreatedAt)
                .orderByDesc(TradeOrder::getId);
        Page<TradeOrder> result = tradeOrderMapper.selectPage(
                new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(result.getRecords().stream().map(this::toView).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    public OrderView getOrder(Long userId, String role, Long orderId) {
        requireLoggedIn(userId);
        if (!"USER".equals(role) && !"MERCHANT".equals(role)) {
            throw BusinessException.forbidden("无权查看订单");
        }
        TradeOrder order = requireOrder(orderId);
        if (!userId.equals(order.getBuyerId()) && !userId.equals(order.getSellerId())) {
            // 非参与方不暴露订单是否存在。
            throw BusinessException.notFound("订单不存在");
        }
        return toView(order);
    }

    @Override
    @Transactional
    public OrderView confirmOrder(Long userId, String role, Long orderId) {
        requireLoggedIn(userId);
        requireRole(role, "MERCHANT", "仅商品所属商家可以确认订单");
        TradeOrder order = requireOrder(orderId);
        requireSeller(order, userId);
        if (order.getStatus() != OrderStatus.PENDING_CONFIRM) {
            throw BusinessException.conflict("订单当前状态不可确认");
        }
        LocalDateTime now = TimeUtils.now();
        int rows = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getSellerId, userId)
                .eq(TradeOrder::getStatus, OrderStatus.PENDING_CONFIRM)
                .set(TradeOrder::getStatus, OrderStatus.CONFIRMED)
                .set(TradeOrder::getConfirmedAt, now)
                .set(TradeOrder::getUpdatedAt, now));
        if (rows != 1) {
            throw BusinessException.conflict("订单状态已变化，请刷新后重试");
        }
        return toView(requireOrder(orderId));
    }

    @Override
    @Transactional
    public OrderView rejectOrder(Long userId, String role, Long orderId, String rejectReason) {
        requireLoggedIn(userId);
        requireRole(role, "MERCHANT", "仅商品所属商家可以拒绝订单");
        TradeOrder order = requireOrder(orderId);
        requireSeller(order, userId);
        if (order.getStatus() != OrderStatus.PENDING_CONFIRM) {
            throw BusinessException.conflict("订单当前状态不可拒绝");
        }
        LocalDateTime now = TimeUtils.now();
        String reason = rejectReason == null || rejectReason.isBlank() ? null : rejectReason.trim();
        int rows = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getSellerId, userId)
                .eq(TradeOrder::getStatus, OrderStatus.PENDING_CONFIRM)
                .set(TradeOrder::getStatus, OrderStatus.REJECTED)
                .set(TradeOrder::getRejectReason, reason)
                .set(TradeOrder::getUpdatedAt, now));
        if (rows != 1) {
            throw BusinessException.conflict("订单状态已变化，请刷新后重试");
        }
        itemStateService.releaseFromOrder(order.getItemId());
        return toView(requireOrder(orderId));
    }

    @Override
    @Transactional
    public OrderView cancelOrder(Long userId, String role, Long orderId) {
        requireLoggedIn(userId);
        requireRole(role, "USER", "仅下单买家可以取消订单");
        TradeOrder order = requireOrder(orderId);
        requireBuyer(order, userId);
        if (order.getStatus() != OrderStatus.PENDING_CONFIRM) {
            throw BusinessException.conflict("订单当前状态不可取消");
        }
        LocalDateTime now = TimeUtils.now();
        int rows = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getBuyerId, userId)
                .eq(TradeOrder::getStatus, OrderStatus.PENDING_CONFIRM)
                .set(TradeOrder::getStatus, OrderStatus.CANCELLED)
                .set(TradeOrder::getCancelledAt, now)
                .set(TradeOrder::getUpdatedAt, now));
        if (rows != 1) {
            throw BusinessException.conflict("订单状态已变化，请刷新后重试");
        }
        itemStateService.releaseFromOrder(order.getItemId());
        return toView(requireOrder(orderId));
    }

    @Override
    @Transactional
    public OrderView completeOrder(Long userId, String role, Long orderId) {
        requireLoggedIn(userId);
        requireRole(role, "USER", "仅下单买家可以确认完成订单");
        TradeOrder order = requireOrder(orderId);
        requireBuyer(order, userId);
        if (order.getStatus() != OrderStatus.CONFIRMED) {
            throw BusinessException.conflict("订单当前状态不可确认完成");
        }
        LocalDateTime now = TimeUtils.now();
        int rows = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, orderId)
                .eq(TradeOrder::getBuyerId, userId)
                .eq(TradeOrder::getStatus, OrderStatus.CONFIRMED)
                .set(TradeOrder::getStatus, OrderStatus.COMPLETED)
                .set(TradeOrder::getCompletedAt, now)
                .set(TradeOrder::getUpdatedAt, now));
        if (rows != 1) {
            throw BusinessException.conflict("订单状态已变化，请刷新后重试");
        }
        itemStateService.markSoldFromOrder(order.getItemId());
        return toView(requireOrder(orderId));
    }

    private void requireLoggedIn(Long userId) {
        if (userId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
    }

    private void requireRole(String role, String expected, String message) {
        if (!expected.equals(role)) {
            throw BusinessException.forbidden(message);
        }
    }

    private TradeOrder requireOrder(Long orderId) {
        if (orderId == null) {
            throw BusinessException.badRequest("订单 ID 不能为空");
        }
        TradeOrder order = tradeOrderMapper.selectById(orderId);
        if (order == null) {
            throw BusinessException.notFound("订单不存在");
        }
        return order;
    }

    private void requireSeller(TradeOrder order, Long userId) {
        if (!userId.equals(order.getSellerId())) {
            throw BusinessException.forbidden("无权操作该订单");
        }
    }

    private void requireBuyer(TradeOrder order, Long userId) {
        if (!userId.equals(order.getBuyerId())) {
            throw BusinessException.forbidden("无权操作该订单");
        }
    }

    private OrderStatus parseStatusOrNull(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw BusinessException.badRequest("订单状态不合法");
        }
    }

    private String nextOrderNo(LocalDateTime now) {
        String random = UUID.randomUUID().toString().replace("-", "")
                .substring(0, 12).toUpperCase(Locale.ROOT);
        return "ORD" + ORDER_TIME.format(now) + random;
    }

    private OrderView toView(TradeOrder order) {
        ItemBrief item = itemQueryService.getBrief(order.getItemId());
        return OrderView.from(order, item, nickname(order.getBuyerId()), nickname(order.getSellerId()));
    }

    private String nickname(Long userId) {
        UserQueryService.UserBrief brief = userQueryService.getBrief(userId);
        return brief == null ? null : brief.nickname();
    }
}
