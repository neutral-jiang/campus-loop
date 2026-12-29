package com.campusloop.membership.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.entity.MembershipOrder;
import com.campusloop.membership.enums.MembershipOrderStatus;
import com.campusloop.membership.enums.MembershipPlan;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import com.campusloop.membership.service.MembershipService;
import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.membership.vo.MembershipPlanView;
import com.campusloop.membership.vo.MembershipStatusView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class MembershipServiceImpl implements MembershipService {

    private static final DateTimeFormatter ORDER_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final MembershipOrderMapper membershipOrderMapper;

    public MembershipServiceImpl(MembershipOrderMapper membershipOrderMapper) {
        this.membershipOrderMapper = membershipOrderMapper;
    }

    @Override
    public List<MembershipPlanView> listPlans() {
        return Arrays.stream(MembershipPlan.values()).map(MembershipPlanView::from).toList();
    }

    @Override
    @Transactional
    public MembershipOrderView createOrder(Long userId, String planCode) {
        if (userId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        MembershipPlan plan = MembershipPlan.fromCode(planCode)
                .orElseThrow(() -> BusinessException.badRequest("会员套餐不存在"));
        LocalDateTime now = TimeUtils.now();
        MembershipOrder order = new MembershipOrder();
        order.setOrderNo("MO" + ORDER_TIME.format(now)
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT));
        order.setUserId(userId);
        order.setPlanCode(plan.getCode());
        order.setPlanName(plan.getPlanName());
        order.setAmount(plan.getPrice());
        order.setDurationDays(plan.getDurationDays());
        order.setStatus(MembershipOrderStatus.PENDING);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        membershipOrderMapper.insert(order);
        return MembershipOrderView.from(order);
    }

    @Override
    public MembershipOrderView getOrder(Long userId, Long orderId) {
        MembershipOrder order = membershipOrderMapper.selectById(orderId);
        if (order == null) {
            throw BusinessException.notFound("会员订单不存在");
        }
        if (!order.getUserId().equals(userId)) {
            throw BusinessException.forbidden("无权查看该会员订单");
        }
        return MembershipOrderView.from(order);
    }

    @Override
    @Transactional
    public MembershipOrderView cancelOrder(Long userId, Long orderId) {
        if (userId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        MembershipOrder target = membershipOrderMapper.selectById(orderId);
        if (target == null) {
            throw BusinessException.notFound("会员订单不存在");
        }
        if (!target.getUserId().equals(userId)) {
            throw BusinessException.forbidden("无权取消该会员订单");
        }
        MembershipOrder order = membershipOrderMapper.selectByUserIdForUpdate(userId).stream()
                .filter(item -> item.getId().equals(orderId))
                .findFirst()
                .orElseThrow(() -> BusinessException.notFound("会员订单不存在"));
        if (order.getStatus() != MembershipOrderStatus.PENDING) {
            throw BusinessException.conflict("仅待支付会员订单可取消");
        }
        order.setStatus(MembershipOrderStatus.CANCELLED);
        order.setUpdatedAt(TimeUtils.now());
        membershipOrderMapper.updateById(order);
        return MembershipOrderView.from(order);
    }

    @Override
    public PageResult<MembershipOrderView> listMyOrders(Long userId, String status, Integer page, Integer pageSize) {
        PageQuery query = PageQuery.of(page, pageSize);
        MembershipOrderStatus parsedStatus = parseStatusOrNull(status);
        LambdaQueryWrapper<MembershipOrder> wrapper = new LambdaQueryWrapper<MembershipOrder>()
                .eq(MembershipOrder::getUserId, userId)
                .eq(parsedStatus != null, MembershipOrder::getStatus, parsedStatus)
                .orderByDesc(MembershipOrder::getId);
        Page<MembershipOrder> result = membershipOrderMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(result.getRecords().stream().map(MembershipOrderView::from).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    public MembershipStatusView getMyStatus(Long userId) {
        MembershipOrder latestPaid = membershipOrderMapper.selectLatestPaid(userId);
        if (latestPaid == null) {
            return MembershipStatusView.inactive();
        }
        boolean active = latestPaid.getValidUntil() != null
                && latestPaid.getValidUntil().isAfter(TimeUtils.now());
        return MembershipStatusView.from(latestPaid, active);
    }

    @Override
    public boolean isActive(Long userId) {
        if (userId == null) {
            return false;
        }
        MembershipOrder latestPaid = membershipOrderMapper.selectLatestPaid(userId);
        return latestPaid != null
                && latestPaid.getValidUntil() != null
                && latestPaid.getValidUntil().isAfter(TimeUtils.now());
    }

    @Override
    public PageResult<MembershipOrderView> listAllOrders(Long userId, String status, Integer page, Integer pageSize) {
        PageQuery query = PageQuery.of(page, pageSize);
        MembershipOrderStatus parsedStatus = parseStatusOrNull(status);
        LambdaQueryWrapper<MembershipOrder> wrapper = new LambdaQueryWrapper<MembershipOrder>()
                .eq(userId != null, MembershipOrder::getUserId, userId)
                .eq(parsedStatus != null, MembershipOrder::getStatus, parsedStatus)
                .orderByDesc(MembershipOrder::getId);
        Page<MembershipOrder> result = membershipOrderMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(result.getRecords().stream().map(MembershipOrderView::from).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    private MembershipOrderStatus parseStatusOrNull(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return MembershipOrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw BusinessException.badRequest("会员订单状态不合法");
        }
    }
}
