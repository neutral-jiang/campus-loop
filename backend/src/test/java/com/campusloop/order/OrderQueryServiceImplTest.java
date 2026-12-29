package com.campusloop.order;

import com.campusloop.common.exception.BusinessException;
import com.campusloop.order.api.ReviewableOrder;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import com.campusloop.order.service.impl.OrderQueryServiceImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderQueryServiceImplTest {

    private final TradeOrderMapper mapper = mock(TradeOrderMapper.class);
    private final OrderQueryServiceImpl service = new OrderQueryServiceImpl(mapper);

    @Test
    void returnsReviewableOrderForCompletedOrder() {
        TradeOrder order = completedOrder();
        when(mapper.selectById(1L)).thenReturn(order);

        ReviewableOrder result = service.getReviewableOrder(1L, 101L);

        assertEquals(1L, result.orderId());
        assertEquals(202L, result.sellerId());
        assertEquals(303L, result.itemId());
        verify(mapper).selectById(1L);
    }

    @Test
    void rejectsMissingOrder() {
        when(mapper.selectById(9L)).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.getReviewableOrder(9L, 101L));

        assertEquals(404, error.getCode());
    }

    @Test
    void rejectsNonBuyer() {
        when(mapper.selectById(1L)).thenReturn(completedOrder());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.getReviewableOrder(1L, 999L));

        assertEquals(403, error.getCode());
    }

    @Test
    void rejectsOrderThatIsNotCompleted() {
        TradeOrder order = completedOrder();
        order.setStatus(OrderStatus.CONFIRMED);
        when(mapper.selectById(1L)).thenReturn(order);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.getReviewableOrder(1L, 101L));

        assertEquals(409, error.getCode());
    }

    @Test
    void rejectsMissingBuyerAndMissingOrderId() {
        BusinessException noBuyer = assertThrows(BusinessException.class,
                () -> service.getReviewableOrder(1L, null));
        assertEquals(401, noBuyer.getCode());

        BusinessException noOrder = assertThrows(BusinessException.class,
                () -> service.getReviewableOrder(null, 101L));
        assertEquals(400, noOrder.getCode());
    }

    private TradeOrder completedOrder() {
        TradeOrder order = new TradeOrder();
        order.setId(1L);
        order.setBuyerId(101L);
        order.setSellerId(202L);
        order.setItemId(303L);
        order.setStatus(OrderStatus.COMPLETED);
        return order;
    }
}
