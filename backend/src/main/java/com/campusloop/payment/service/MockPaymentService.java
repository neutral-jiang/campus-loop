package com.campusloop.payment.service;

import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.payment.enums.PaymentOutcome;

public interface MockPaymentService {

    /**
     * 对会员订单执行模拟支付。同一订单重复成功支付必须幂等。
     */
    MembershipOrderView pay(Long orderId, Long userId, PaymentOutcome outcome);
}
