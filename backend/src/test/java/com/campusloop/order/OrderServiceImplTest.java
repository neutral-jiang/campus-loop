package com.campusloop.order;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.item.api.ItemStateService;
import com.campusloop.item.api.OrderItemSnapshot;
import com.campusloop.membership.api.MembershipQueryService;
import com.campusloop.order.dto.OrderCreateRequest;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import com.campusloop.order.service.impl.OrderServiceImpl;
import com.campusloop.order.vo.OrderView;
import com.campusloop.user.service.UserQueryService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceImplTest {

    private final TradeOrderMapper mapper = mock(TradeOrderMapper.class);
    private final ItemStateService itemStateService = mock(ItemStateService.class);
    private final ItemQueryService itemQueryService = mock(ItemQueryService.class);
    private final MembershipQueryService membershipQueryService = mock(MembershipQueryService.class);
    private final UserQueryService userQueryService = mock(UserQueryService.class);
    private final OrderServiceImpl service = new OrderServiceImpl(
            mapper, itemStateService, itemQueryService, membershipQueryService, userQueryService);

    @BeforeAll
    static void initLambdaMetadata() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), TradeOrder.class);
    }

    @BeforeEach
    void stubViewData() {
        when(itemQueryService.getBrief(303L)).thenReturn(
                new ItemBrief(303L, 202L, "二手教材", new BigDecimal("12.34"),
                        "/uploads/cover.png", 10L, "图书教材", "LOCKED"));
        when(userQueryService.getBrief(101L)).thenReturn(
                new UserQueryService.UserBrief(101L, "buyer", "买家", "USER", "ACTIVE"));
        when(userQueryService.getBrief(202L)).thenReturn(
                new UserQueryService.UserBrief(202L, "seller", "商家", "MERCHANT", "ACTIVE"));
    }

    @Test
    void createsOrderWithSnapshotPriceAndPendingStatus() {
        when(membershipQueryService.isActive(101L)).thenReturn(true);
        when(itemStateService.lockForOrder(303L)).thenReturn(snapshot());
        doAnswer(invocation -> {
            TradeOrder order = invocation.getArgument(0);
            order.setId(1L);
            return 1;
        }).when(mapper).insert(any(TradeOrder.class));

        OrderView view = service.createOrder(101L, "USER", new OrderCreateRequest(303L));

        assertEquals("1", view.id());
        assertTrue(view.orderNo().startsWith("ORD"));
        assertEquals("PENDING_CONFIRM", view.status());
        assertEquals("12.34", view.price());
        assertEquals("二手教材", view.itemTitle());
        assertEquals("买家", view.buyerNickname());
        verify(itemStateService).lockForOrder(303L);
        ArgumentCaptor<TradeOrder> captor = ArgumentCaptor.forClass(TradeOrder.class);
        verify(mapper).insert(captor.capture());
        assertEquals(new BigDecimal("12.34"), captor.getValue().getPrice());
        assertEquals(OrderStatus.PENDING_CONFIRM, captor.getValue().getStatus());
    }

    @Test
    void rejectsNonMemberBeforeLockingItem() {
        when(membershipQueryService.isActive(101L)).thenReturn(false);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createOrder(101L, "USER", new OrderCreateRequest(303L)));

        assertEquals(403, error.getCode());
        verify(itemStateService, never()).lockForOrder(any());
        verify(mapper, never()).insert(any(TradeOrder.class));
    }

    @Test
    void rejectsMerchantAndNonBuyerRolesForCreate() {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createOrder(101L, "MERCHANT", new OrderCreateRequest(303L)));

        assertEquals(403, error.getCode());
        verify(membershipQueryService, never()).isActive(any());
    }

    @Test
    void rejectsSelfPurchaseAfterLockAndDoesNotInsertOrder() {
        when(membershipQueryService.isActive(101L)).thenReturn(true);
        when(itemStateService.lockForOrder(303L))
                .thenReturn(new OrderItemSnapshot(303L, 101L, "自己的商品",
                        new BigDecimal("12.34"), null, 10L, "图书教材"));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createOrder(101L, "USER", new OrderCreateRequest(303L)));

        assertEquals(403, error.getCode());
        verify(mapper, never()).insert(any(TradeOrder.class));
    }

    @Test
    void propagatesItemLockConflict() {
        when(membershipQueryService.isActive(101L)).thenReturn(true);
        when(itemStateService.lockForOrder(303L))
                .thenThrow(BusinessException.conflict("商品当前不可下单"));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createOrder(101L, "USER", new OrderCreateRequest(303L)));

        assertEquals(409, error.getCode());
        verify(mapper, never()).insert(any(TradeOrder.class));
    }

    @Test
    void merchantConfirmsOnlyOwnPendingOrder() {
        TradeOrder pending = order(OrderStatus.PENDING_CONFIRM);
        TradeOrder confirmed = order(OrderStatus.CONFIRMED);
        when(mapper.selectById(1L)).thenReturn(pending, confirmed);
        when(mapper.update(any(), any())).thenReturn(1);

        OrderView view = service.confirmOrder(202L, "MERCHANT", 1L);

        assertEquals("CONFIRMED", view.status());
        verify(mapper).update(any(), any());
    }

    @Test
    void rejectsConfirmByNonSellerAndIllegalState() {
        TradeOrder pending = order(OrderStatus.PENDING_CONFIRM);
        when(mapper.selectById(1L)).thenReturn(pending);

        BusinessException nonSeller = assertThrows(BusinessException.class,
                () -> service.confirmOrder(101L, "MERCHANT", 1L));
        assertEquals(403, nonSeller.getCode());

        TradeOrder completed = order(OrderStatus.COMPLETED);
        when(mapper.selectById(1L)).thenReturn(completed);
        BusinessException illegal = assertThrows(BusinessException.class,
                () -> service.confirmOrder(202L, "MERCHANT", 1L));
        assertEquals(409, illegal.getCode());
    }

    @Test
    void rejectCancelCompleteReleaseOrSellItem() {
        TradeOrder pending = order(OrderStatus.PENDING_CONFIRM);
        TradeOrder rejected = order(OrderStatus.REJECTED);
        TradeOrder cancelled = order(OrderStatus.CANCELLED);
        TradeOrder confirmed = order(OrderStatus.CONFIRMED);
        TradeOrder completed = order(OrderStatus.COMPLETED);

        when(mapper.update(any(), any())).thenReturn(1);

        when(mapper.selectById(1L)).thenReturn(pending, rejected);
        assertEquals("REJECTED", service.rejectOrder(202L, "MERCHANT", 1L, " 商品已售出 ").status());
        verify(itemStateService).releaseFromOrder(303L);

        when(mapper.selectById(2L)).thenReturn(pending, cancelled);
        assertEquals("CANCELLED", service.cancelOrder(101L, "USER", 2L).status());
        verify(itemStateService, org.mockito.Mockito.times(2)).releaseFromOrder(303L);

        when(mapper.selectById(3L)).thenReturn(confirmed, completed);
        assertEquals("COMPLETED", service.completeOrder(101L, "USER", 3L).status());
        verify(itemStateService).markSoldFromOrder(303L);
    }

    @Test
    void rejectsWrongActorForCancelAndComplete() {
        when(mapper.selectById(1L)).thenReturn(order(OrderStatus.PENDING_CONFIRM));

        BusinessException cancel = assertThrows(BusinessException.class,
                () -> service.cancelOrder(202L, "USER", 1L));
        assertEquals(403, cancel.getCode());
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.completeOrder(202L, "USER", 1L)).getCode());
    }

    @Test
    void nonParticipantCannotViewOrderAndUnknownStatusIsRejected() {
        when(mapper.selectById(1L)).thenReturn(order(OrderStatus.PENDING_CONFIRM));

        BusinessException notParticipant = assertThrows(BusinessException.class,
                () -> service.getOrder(999L, "USER", 1L));
        assertEquals(404, notParticipant.getCode());

        BusinessException badStatus = assertThrows(BusinessException.class,
                () -> service.listOrders(101L, "USER", "NOT_A_STATUS", 1, 10));
        assertEquals(400, badStatus.getCode());
    }

    private TradeOrder order(OrderStatus status) {
        TradeOrder order = new TradeOrder();
        order.setId(1L);
        order.setOrderNo("ORD-TEST");
        order.setItemId(303L);
        order.setBuyerId(101L);
        order.setSellerId(202L);
        order.setPrice(new BigDecimal("12.34"));
        order.setStatus(status);
        return order;
    }

    private OrderItemSnapshot snapshot() {
        return new OrderItemSnapshot(303L, 202L, "二手教材", new BigDecimal("12.34"),
                "/uploads/cover.png", 10L, "图书教材");
    }
}
