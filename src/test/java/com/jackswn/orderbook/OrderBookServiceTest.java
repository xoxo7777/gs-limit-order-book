package com.jackswn.orderbook;

import com.jackswn.orderbook.domain.*;
import com.jackswn.orderbook.domain.Order.Side;
import com.jackswn.orderbook.domain.Order.OrderType;
import com.jackswn.orderbook.exception.OrderNotFoundException;
import com.jackswn.orderbook.metrics.OrderBookMetrics;
import com.jackswn.orderbook.service.OrderBookService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class OrderBookServiceTest {

    private OrderBookService service;

    @BeforeEach
    void setUp() {
        OrderBookMetrics metrics = new OrderBookMetrics(new SimpleMeterRegistry());
        service = new OrderBookService(metrics);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Order limit(String symbol, Side side, String price, long qty) {
        return new Order(UUID.randomUUID(), symbol, side, OrderType.LIMIT,
                new BigDecimal(price), qty, System.nanoTime(), "user-1");
    }

    // ------------------------------------------------------------------
    // Test 1: Multi-symbol isolation — trades in AAPL don't affect MSFT
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Multi-symbol isolation: AAPL trades do not affect MSFT book")
    void multiSymbolIsolation() {
        service.submitOrder(limit("AAPL", Side.SELL, "150.00", 10));
        service.submitOrder(limit("AAPL", Side.BUY,  "150.00", 10));

        // MSFT book should be empty
        OrderBookSnapshot msftSnap = service.getSnapshot("MSFT", 10);
        assertThat(msftSnap.bids()).isEmpty();
        assertThat(msftSnap.asks()).isEmpty();
        assertThat(msftSnap.lastTradeQty()).isEqualTo(0);
    }

    // ------------------------------------------------------------------
    // Test 2: Snapshot after trades reflects updated state
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Snapshot after trades reflects last trade price and empty sides")
    void snapshotAfterTrades() {
        service.submitOrder(limit("TSLA", Side.SELL, "200.00", 5));
        service.submitOrder(limit("TSLA", Side.BUY,  "200.00", 5));

        OrderBookSnapshot snap = service.getSnapshot("TSLA", 10);

        assertThat(snap.bids()).isEmpty();
        assertThat(snap.asks()).isEmpty();
        assertThat(snap.lastTradePrice()).isEqualByComparingTo("200.00");
        assertThat(snap.lastTradeQty()).isEqualTo(5);
    }

    // ------------------------------------------------------------------
    // Test 3: Cancel non-existent order throws OrderNotFoundException
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Cancelling a non-existent order throws OrderNotFoundException")
    void cancelNonExistentThrows() {
        assertThatThrownBy(() -> service.cancelOrder(UUID.randomUUID(), "AAPL"))
                .isInstanceOf(OrderNotFoundException.class);
    }

    // ------------------------------------------------------------------
    // Test 4: Depth levels are respected in the snapshot
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Snapshot respects maxLevels parameter for depth")
    void depthLevelsRespected() {
        // Add 5 distinct ask price levels
        for (int i = 1; i <= 5; i++) {
            service.submitOrder(limit("NVDA", Side.SELL, String.valueOf(100 + i), 10));
        }

        // Request only top 3 levels
        OrderBookSnapshot snap = service.getSnapshot("NVDA", 3);

        assertThat(snap.asks()).hasSize(3);
        // First level should be the lowest ask (100+1 = 101)
        assertThat(snap.asks().get(0).price()).isEqualByComparingTo("101");
    }
}
