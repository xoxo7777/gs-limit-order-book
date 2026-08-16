package com.jackswn.orderbook.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * Point-in-time snapshot of an order book for a single symbol.
 * Bids are sorted highest-price-first; asks lowest-price-first.
 */
public record OrderBookSnapshot(
        String symbol,
        List<PriceLevelSummary> bids,
        List<PriceLevelSummary> asks,
        BigDecimal lastTradePrice,
        long lastTradeQty,
        long timestamp   // System.nanoTime() when snapshot was taken
) {}
