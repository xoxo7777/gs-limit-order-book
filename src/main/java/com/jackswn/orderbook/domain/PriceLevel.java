package com.jackswn.orderbook.domain;

import java.math.BigDecimal;
import java.util.LinkedList;

/**
 * A single price level in the order book.
 * Orders are stored in a LinkedList to preserve time-priority (FIFO).
 * Not thread-safe — synchronisation is handled by the enclosing OrderBook.
 */
public final class PriceLevel {

    private final BigDecimal price;
    private final LinkedList<OrderState> orders = new LinkedList<>();

    public PriceLevel(BigDecimal price) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("price must be positive");
        this.price = price;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public LinkedList<OrderState> getOrders() {
        return orders;
    }

    public void addOrder(OrderState state) {
        orders.addLast(state);
    }

    /**
     * Total remaining quantity across all orders at this price level.
     */
    public long totalRemainingQty() {
        long total = 0;
        for (OrderState s : orders) {
            total += s.getRemainingQty();
        }
        return total;
    }

    public boolean isEmpty() {
        return orders.isEmpty();
    }

    public int orderCount() {
        return orders.size();
    }
}
