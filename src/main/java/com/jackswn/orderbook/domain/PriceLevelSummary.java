package com.jackswn.orderbook.domain;

import java.math.BigDecimal;

/**
 * Summary of a single price level for snapshot/depth responses.
 */
public record PriceLevelSummary(
        BigDecimal price,
        long totalQty,
        int orderCount
) {}
