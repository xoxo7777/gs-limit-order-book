package com.jackswn.orderbook.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Immutable order record. remainingQty is tracked via a separate mutable wrapper
 * so the record identity is stable while fill state evolves.
 *
 * status is updated by the matching engine via the companion {@link OrderState}.
 */
public record Order(
        UUID orderId,
        String symbol,
        Side side,
        OrderType type,
        BigDecimal price,       // null for MARKET orders
        long quantity,
        long timestamp,         // System.nanoTime() at submission
        String userId
) {
    public enum Side { BUY, SELL }
    public enum OrderType { LIMIT, MARKET, CANCEL }
    public enum Status { OPEN, PARTIAL, FILLED, CANCELLED }

    /** Compact constructor validates invariants. */
    public Order {
        if (orderId == null) throw new IllegalArgumentException("orderId must not be null");
        if (symbol == null || symbol.isBlank()) throw new IllegalArgumentException("symbol must not be blank");
        if (side == null) throw new IllegalArgumentException("side must not be null");
        if (type == null) throw new IllegalArgumentException("type must not be null");
        if (type == OrderType.LIMIT && price == null) throw new IllegalArgumentException("LIMIT order requires a price");
        if (type == OrderType.LIMIT && price.compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("LIMIT price must be positive");
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive");
    }
}
