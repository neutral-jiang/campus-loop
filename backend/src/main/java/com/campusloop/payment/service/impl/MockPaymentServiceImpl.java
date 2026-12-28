package com.campusloop.payment.service.impl;

import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.entity.MembershipOrder;
import com.campusloop.membership.enums.MembershipOrderStatus;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.payment.enums.PaymentOutcome;
import com.campusloop.payment.service.MockPaymentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MockPaymentServiceImpl implements MockPaymentService {

    private final MembershipOrderMapper membershipOrderMapper;

    public MockPaymentServiceImpl(MembershipOrderMapper membershipOrderMapper) {
        this.membershipOrderMapper = membershipOrderMapper;
    }

    @Override
    @Transactional
    public MembershipOrderView pay(Long orderId, Long userId, PaymentOutcome outcome) {
        if (userId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        MembershipOrder target = membershipOrderMapper.selectById(orderId);
        if (target == null) {
            throw BusinessException.notFound("会员订单不存在");
        }
        if (!target.getUserId().equals(userId)) {
            throw BusinessException.forbidden("无权支付该会员订单");
        }
        if (outcome == null) {
            throw BusinessException.badRequest("模拟支付结果不能为空");
        }

        List<MembershipOrder> lockedOrders = membershipOrderMapper.selectByUserIdForUpdate(userId);
        MembershipOrder order = lockedOrders.stream()
                .filter(item -> item.getId().equals(orderId))
                .findFirst()
                .orElseThrow(() -> BusinessException.notFound("会员订单不存在"));

        if (order.getStatus() == MembershipOrderStatus.PAID) {
            // 幂等：重复的成功支付直接返回原订单，不再次延长会员，也不重复计入收入。
            return MembershipOrderView.from(order);
        }
        if (order.getStatus() == MembershipOrderStatus.CANCELLED) {
            throw BusinessException.conflict("会员订单已取消，无法支付");
        }

        LocalDateTime now = TimeUtils.now();
        if (outcome == PaymentOutcome.FAILED) {
            if (order.getStatus() != MembershipOrderStatus.FAILED) {
                order.setStatus(MembershipOrderStatus.FAILED);
                order.setUpdatedAt(now);
                membershipOrderMapper.updateById(order);
            }
            return MembershipOrderView.from(order);
        }

        LocalDateTime latestValidUntil = null;
        for (MembershipOrder item : lockedOrders) {
            if (item.getStatus() == MembershipOrderStatus.PAID
                    && item.getValidUntil() != null
                    && (latestValidUntil == null || item.getValidUntil().isAfter(latestValidUntil))) {
                latestValidUntil = item.getValidUntil();
            }
        }
        LocalDateTime validFrom = latestValidUntil != null && latestValidUntil.isAfter(now)
                ? latestValidUntil : now;
        int durationDays = order.getDurationDays() == null ? 0 : order.getDurationDays();
        order.setStatus(MembershipOrderStatus.PAID);
        order.setPaidAt(now);
        order.setValidFrom(validFrom);
        order.setValidUntil(validFrom.plusDays(durationDays));
        order.setUpdatedAt(now);
        membershipOrderMapper.updateById(order);
        return MembershipOrderView.from(order);
    }
}
