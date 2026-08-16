package com.jackswn.orderbook.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Represents a completed match between a buy order and a sell order.
 */
public record Trade(
        UUID tradeId,
        String symbol,
        UUID buyOrderId,
        UUID sellOrderId,
        BigDecimal price,
        long quantity,
        long timestamp   // System.nanoTime()
) {
    public Trade {
        if (tradeId == null) throw new IllegalArgumentException("tradeId must not be null");
        if (symbol == null || symbol.isBlank()) throw new IllegalArgumentException("symbol must not be blank");
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("trade price must be positive");
        if (quantity <= 0) throw new IllegalArgumentException("trade quantity must be positive");
    }
}
