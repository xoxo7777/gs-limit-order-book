package com.jackswn.orderbook.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Mutable companion to an immutable {@link Order} that tracks fill state.
 * The matching engine mutates this object; the original Order record is never changed.
 */
public final class OrderState {

    private final Order order;
    private volatile long remainingQty;
    private volatile Order.Status status;

    public OrderState(Order order) {
        this.order = order;
        this.remainingQty = order.quantity();
        this.status = Order.Status.OPEN;
    }

    public Order getOrder() {
        return order;
    }

    public UUID getOrderId() {
        return order.orderId();
    }

    public long getRemainingQty() {
        return remainingQty;
    }

    public Order.Status getStatus() {
        return status;
    }

    /**
     * Reduce remaining quantity by {@code filled} units.
     * Updates status to PARTIAL or FILLED automatically.
     */
    public void fill(long filled) {
        if (filled <= 0 || filled > remainingQty) {
            throw new IllegalArgumentException(
                    "Invalid fill qty " + filled + " for remainingQty " + remainingQty);
        }
        remainingQty -= filled;
        status = (remainingQty == 0) ? Order.Status.FILLED : Order.Status.PARTIAL;
    }

    public void cancel() {
        this.status = Order.Status.CANCELLED;
        this.remainingQty = 0;
    }

    public boolean isFilled() {
        return status == Order.Status.FILLED;
    }

    public boolean isCancelled() {
        return status == Order.Status.CANCELLED;
    }

    public boolean isActive() {
        return status == Order.Status.OPEN || status == Order.Status.PARTIAL;
    }

    public BigDecimal getPrice() {
        return order.price();
    }

    public Order.Side getSide() {
        return order.side();
    }

    public String getSymbol() {
        return order.symbol();
    }

    public String getUserId() {
        return order.userId();
    }
}
