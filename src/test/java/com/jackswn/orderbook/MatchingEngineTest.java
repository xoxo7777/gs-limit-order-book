package com.jackswn.orderbook;

import com.jackswn.orderbook.book.MatchingEngine;
import com.jackswn.orderbook.domain.*;
import com.jackswn.orderbook.domain.Order.Side;
import com.jackswn.orderbook.domain.Order.OrderType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

/**
 * Unit tests for {@link MatchingEngine} in isolation.
 * We construct minimal bid/ask maps and verify trade output directly.
 */
class MatchingEngineTest {

    private MatchingEngine engine;

    @BeforeEach
    void setUp() {
        engine = new MatchingEngine();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private OrderState restingAsk(String price, long qty) {
        Order o = new Order(UUID.randomUUID(), "SYM", Side.SELL, OrderType.LIMIT,
                new BigDecimal(price), qty, System.nanoTime(), "maker");
        return new OrderState(o);
    }

    private OrderState restingBid(String price, long qty) {
        Order o = new Order(UUID.randomUUID(), "SYM", Side.BUY, OrderType.LIMIT,
                new BigDecimal(price), qty, System.nanoTime(), "maker");
        return new OrderState(o);
    }

    private OrderState incomingBuy(String price, long qty, OrderType type) {
        Order o = new Order(UUID.randomUUID(), "SYM", Side.BUY, type,
                type == OrderType.MARKET ? null : new BigDecimal(price),
                qty, System.nanoTime(), "taker");
        return new OrderState(o);
    }

    private OrderState incomingSell(String price, long qty, OrderType type) {
        Order o = new Order(UUID.randomUUID(), "SYM", Side.SELL, type,
                type == OrderType.MARKET ? null : new BigDecimal(price),
                qty, System.nanoTime(), "taker");
        return new OrderState(o);
    }

    private TreeMap<BigDecimal, PriceLevel> asks(OrderState... resting) {
        TreeMap<BigDecimal, PriceLevel> map = new TreeMap<>();
        for (OrderState s : resting) {
            map.computeIfAbsent(s.getPrice(), PriceLevel::new).addOrder(s);
        }
        return map;
    }

    private TreeMap<BigDecimal, PriceLevel> bids(OrderState... resting) {
        TreeMap<BigDecimal, PriceLevel> map = new TreeMap<>(Comparator.reverseOrder());
        for (OrderState s : resting) {
            map.computeIfAbsent(s.getPrice(), PriceLevel::new).addOrder(s);
        }
        return map;
    }

    // ------------------------------------------------------------------
    // Test 1: Exact quantity match — one trade, both sides fully filled
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Exact quantity match produces one trade, both sides filled")
    void exactQtyMatch() {
        OrderState ask = restingAsk("100.00", 10);
        OrderState buy = incomingBuy("100.00", 10, OrderType.LIMIT);

        List<Trade> trades = engine.match(buy, asks(ask), false);

        assertThat(trades).hasSize(1);
        assertThat(trades.get(0).quantity()).isEqualTo(10);
        assertThat(trades.get(0).price()).isEqualByComparingTo("100.00");
        assertThat(buy.isFilled()).isTrue();
        assertThat(ask.isFilled()).isTrue();
    }

    // ------------------------------------------------------------------
    // Test 2: Buyer partially fills — buyer gets less than requested
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Buyer partial fill: resting ask smaller than incoming buy")
    void buyerPartialFill() {
        OrderState ask = restingAsk("100.00", 4);
        OrderState buy = incomingBuy("100.00", 10, OrderType.LIMIT);

        List<Trade> trades = engine.match(buy, asks(ask), false);

        assertThat(trades).hasSize(1);
        assertThat(trades.get(0).quantity()).isEqualTo(4);
        assertThat(buy.getRemainingQty()).isEqualTo(6);
        assertThat(ask.isFilled()).isTrue();
    }

    // ------------------------------------------------------------------
    // Test 3: Seller partial fill — resting bid smaller than incoming sell
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Seller partial fill: resting bid smaller than incoming sell")
    void sellerPartialFill() {
        OrderState bid = restingBid("100.00", 3);
        OrderState sell = incomingSell("100.00", 8, OrderType.LIMIT);

        List<Trade> trades = engine.match(sell, bids(bid), false);

        assertThat(trades).hasSize(1);
        assertThat(trades.get(0).quantity()).isEqualTo(3);
        assertThat(sell.getRemainingQty()).isEqualTo(5);
        assertThat(bid.isFilled()).isTrue();
    }

    // ------------------------------------------------------------------
    // Test 4: Market buy sweeps multiple ask levels
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Market buy sweeps multiple ask price levels")
    void marketBuySweepsMultipleLevels() {
        OrderState ask1 = restingAsk("100.00", 5);
        OrderState ask2 = restingAsk("101.00", 5);
        OrderState ask3 = restingAsk("102.00", 5);
        OrderState buy  = incomingBuy(null, 13, OrderType.MARKET);

        List<Trade> trades = engine.match(buy, asks(ask1, ask2, ask3), false);

        assertThat(trades).hasSize(3);
        assertThat(trades.stream().mapToLong(Trade::quantity).sum()).isEqualTo(13);
        assertThat(buy.getRemainingQty()).isEqualTo(2);  // 15 available, 13 requested → 2 unmatched from ask3
    }

    // ------------------------------------------------------------------
    // Test 5: Market sell sweeps multiple bid levels
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Market sell sweeps multiple bid price levels")
    void marketSellSweepsMultipleLevels() {
        OrderState bid1 = restingBid("100.00", 4);
        OrderState bid2 = restingBid("99.00",  4);
        OrderState sell = incomingSell(null, 7, OrderType.MARKET);

        List<Trade> trades = engine.match(sell, bids(bid1, bid2), false);

        assertThat(trades).hasSize(2);
        assertThat(trades.stream().mapToLong(Trade::quantity).sum()).isEqualTo(7);
    }

    // ------------------------------------------------------------------
    // Test 6: Empty opposite side → no match
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Empty opposite side produces no trades")
    void emptyBookNoMatch() {
        TreeMap<BigDecimal, PriceLevel> emptyAsks = new TreeMap<>();
        OrderState buy = incomingBuy("100.00", 10, OrderType.LIMIT);

        List<Trade> trades = engine.match(buy, emptyAsks, false);

        assertThat(trades).isEmpty();
        assertThat(buy.getRemainingQty()).isEqualTo(10);
    }
}
