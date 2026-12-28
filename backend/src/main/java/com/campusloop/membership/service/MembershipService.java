package com.campusloop.membership.service;

import com.campusloop.common.api.PageResult;
import com.campusloop.membership.api.MembershipQueryService;
import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.membership.vo.MembershipPlanView;
import com.campusloop.membership.vo.MembershipStatusView;

import java.util.List;

public interface MembershipService extends MembershipQueryService {

    List<MembershipPlanView> listPlans();

    MembershipOrderView createOrder(Long userId, String planCode);

    MembershipOrderView getOrder(Long userId, Long orderId);

    MembershipOrderView cancelOrder(Long userId, Long orderId);

    PageResult<MembershipOrderView> listMyOrders(Long userId, String status, Integer page, Integer pageSize);

    MembershipStatusView getMyStatus(Long userId);

    PageResult<MembershipOrderView> listAllOrders(Long userId, String status, Integer page, Integer pageSize);
}
