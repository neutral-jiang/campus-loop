package com.campusloop.order;

import com.campusloop.order.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderStatusTest {

    @Test
    void pendingConfirmCanMoveToConfirmedRejectedOrCancelled() {
        assertTrue(OrderStatus.PENDING_CONFIRM.canTransitionTo(OrderStatus.CONFIRMED));
        assertTrue(OrderStatus.PENDING_CONFIRM.canTransitionTo(OrderStatus.REJECTED));
        assertTrue(OrderStatus.PENDING_CONFIRM.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.PENDING_CONFIRM.canTransitionTo(OrderStatus.COMPLETED));
    }

    @Test
    void confirmedCanOnlyMoveToCompleted() {
        assertTrue(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.COMPLETED));
        assertFalse(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.REJECTED));
        assertFalse(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.CONFIRMED));
    }

    @Test
    void terminalStatesCannotMove() {
        for (OrderStatus terminal : Arrays.stream(OrderStatus.values())
                .filter(OrderStatus::isTerminal).toList()) {
            for (OrderStatus target : OrderStatus.values()) {
                assertFalse(terminal.canTransitionTo(target));
            }
            assertTrue(terminal.isTerminal());
        }
        assertTrue(OrderStatus.COMPLETED.isTerminal());
        assertTrue(OrderStatus.REJECTED.isTerminal());
        assertTrue(OrderStatus.CANCELLED.isTerminal());
    }

    @Test
    void nullTargetIsNotAValidTransition() {
        assertFalse(OrderStatus.PENDING_CONFIRM.canTransitionTo(null));
        assertFalse(OrderStatus.CONFIRMED.canTransitionTo(null));
    }
}
