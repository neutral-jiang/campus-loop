package com.campusloop.order.enums;

/**
 * 交易订单状态。状态含义与允许的转换见《最小开工契约》§5.2。
 */
public enum OrderStatus {
    PENDING_CONFIRM(false),
    CONFIRMED(false),
    COMPLETED(true),
    REJECTED(true),
    CANCELLED(true);

    private final boolean terminal;

    OrderStatus(boolean terminal) {
        this.terminal = terminal;
    }

    public boolean isTerminal() {
        return terminal;
    }

    /**
     * 判断当前状态是否允许转换到目标状态。
     */
    public boolean canTransitionTo(OrderStatus target) {
        if (target == null || terminal) {
            return false;
        }
        return switch (this) {
            case PENDING_CONFIRM -> target == CONFIRMED || target == REJECTED || target == CANCELLED;
            case CONFIRMED -> target == COMPLETED;
            default -> false;
        };
    }
}
