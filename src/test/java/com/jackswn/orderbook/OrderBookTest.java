package com.jackswn.orderbook;

import com.jackswn.orderbook.book.MatchingEngine;
import com.jackswn.orderbook.book.OrderBook;
import com.jackswn.orderbook.book.OrderRegistry;
import com.jackswn.orderbook.domain.*;
import com.jackswn.orderbook.domain.Order.Side;
import com.jackswn.orderbook.domain.Order.OrderType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class OrderBookTest {

    private OrderBook book;

    @BeforeEach
    void setUp() {
        book = new OrderBook("AAPL",
                new OrderRegistry(),
                new MatchingEngine());
    }

    // ------------------------------------------------------------------
    // Helper factory
    // ------------------------------------------------------------------

    private Order limitOrder(Side side, String price, long qty) {
        return new Order(UUID.randomUUID(), "AAPL", side, OrderType.LIMIT,
                new BigDecimal(price), qty, System.nanoTime(), "user-1");
    }

    private Order limitOrderUser(Side side, String price, long qty, String userId) {
        return new Order(UUID.randomUUID(), "AAPL", side, OrderType.LIMIT,
                new BigDecimal(price), qty, System.nanoTime(), userId);
    }

    private Order marketOrder(Side side, long qty) {
        return new Order(UUID.randomUUID(), "AAPL", side, OrderType.MARKET,
                null, qty, System.nanoTime(), "user-1");
    }

    // ------------------------------------------------------------------
    // Test 1: LIMIT buy and sell that cross → one trade
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Limit buy and sell cross → one trade at ask price")
    void limitBuySellMatch() {
        book.submitOrder(limitOrder(Side.SELL, "100.00", 10));
        List<Trade> trades = book.submitOrder(limitOrder(Side.BUY, "100.00", 10));

        assertThat(trades).hasSize(1);
        Trade t = trades.get(0);
        assertThat(t.price()).isEqualByComparingTo("100.00");
        assertThat(t.quantity()).isEqualTo(10);
        assertThat(t.symbol()).isEqualTo("AAPL");
    }

    // ------------------------------------------------------------------
    // Test 2: Partial fill — buyer wants more than available
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Partial fill: buyer wants 10, only 7 available → trade qty 7, remainder on book")
    void partialFillBuy() {
        book.submitOrder(limitOrder(Side.SELL, "50.00", 7));
        List<Trade> trades = book.submitOrder(limitOrder(Side.BUY, "50.00", 10));

        assertThat(trades).hasSize(1);
        assertThat(trades.get(0).quantity()).isEqualTo(7);

        // 3 units should now be resting on the bid side
        OrderBookSnapshot snap = book.snapshot(10);
        assertThat(snap.bids()).hasSize(1);
        assertThat(snap.bids().get(0).totalQty()).isEqualTo(3);
    }

    // ------------------------------------------------------------------
    // Test 3: No cross → no match, both orders resting
    // ------------------------------------------------------------------
    @Test
    @DisplayName("No cross: bid below ask → no match")
    void noCrossNoMatch() {
        book.submitOrder(limitOrder(Side.BUY,  "99.00", 10));
        List<Trade> trades = book.submitOrder(limitOrder(Side.SELL, "100.00", 10));

        assertThat(trades).isEmpty();
        OrderBookSnapshot snap = book.snapshot(10);
        assertThat(snap.bids()).hasSize(1);
        assertThat(snap.asks()).hasSize(1);
    }

    // ------------------------------------------------------------------
    // Test 4: MARKET order fills at best available price
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Market buy order fills at best (lowest) ask price")
    void marketOrderFillsBestPrice() {
        book.submitOrder(limitOrder(Side.SELL, "101.00", 5));
        book.submitOrder(limitOrder(Side.SELL, "100.00", 5));  // better ask

        List<Trade> trades = book.submitOrder(marketOrder(Side.BUY, 5));

        assertThat(trades).hasSize(1);
        assertThat(trades.get(0).price()).isEqualByComparingTo("100.00");
        assertThat(trades.get(0).quantity()).isEqualTo(5);
    }

    // ------------------------------------------------------------------
    // Test 5: MARKET order — insufficient liquidity → partial fill
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Market order fills as much as possible when insufficient liquidity")
    void marketOrderPartialFillInsufficientLiquidity() {
        book.submitOrder(limitOrder(Side.SELL, "100.00", 3));  // only 3 available

        List<Trade> trades = book.submitOrder(marketOrder(Side.BUY, 10));

        assertThat(trades).hasSize(1);
        assertThat(trades.get(0).quantity()).isEqualTo(3);
        // Market order leftover is NOT rested on the book
        OrderBookSnapshot snap = book.snapshot(10);
        assertThat(snap.bids()).isEmpty();
    }

    // ------------------------------------------------------------------
    // Test 6: Cancel removes order from the book
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Cancelled order no longer participates in matching")
    void cancelRemovesOrder() {
        Order sell = limitOrder(Side.SELL, "100.00", 10);
        book.submitOrder(sell);

        boolean cancelled = book.cancelOrder(sell.orderId());
        assertThat(cancelled).isTrue();

        // Buy that would have matched should yield no trades
        List<Trade> trades = book.submitOrder(limitOrder(Side.BUY, "100.00", 10));
        assertThat(trades).isEmpty();
    }

    // ------------------------------------------------------------------
    // Test 7: Price-time priority — earlier order at same price fills first
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Price-time priority: earlier order at same price fills before later order")
    void priceTimePriority() {
        Order sell1 = limitOrder(Side.SELL, "100.00", 5);
        Order sell2 = limitOrder(Side.SELL, "100.00", 5);
        book.submitOrder(sell1);
        book.submitOrder(sell2);

        // Buy enough to fill exactly sell1
        List<Trade> trades = book.submitOrder(limitOrder(Side.BUY, "100.00", 5));

        assertThat(trades).hasSize(1);
        // The sell order that arrived first (sell1) should have been matched
        assertThat(trades.get(0).sellOrderId()).isEqualTo(sell1.orderId());
    }

    // ------------------------------------------------------------------
    // Test 8: One large buy fills multiple sell orders (multiple fills)
    // ------------------------------------------------------------------
    @Test
    @DisplayName("One incoming buy order generates multiple trades across price levels")
    void multipleFillsOneOrder() {
        book.submitOrder(limitOrder(Side.SELL, "100.00", 3));
        book.submitOrder(limitOrder(Side.SELL, "101.00", 4));
        book.submitOrder(limitOrder(Side.SELL, "102.00", 5));

        List<Trade> trades = book.submitOrder(limitOrder(Side.BUY, "105.00", 12));

        assertThat(trades).hasSize(3);
        assertThat(trades.stream().mapToLong(Trade::quantity).sum()).isEqualTo(12);
    }

    // ------------------------------------------------------------------
    // Test 9: Self-trade prevention — same user's orders do not match
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Self-trade prevention: orders from same userId do not match each other")
    void selfTradePrevention() {
        // user-A posts a sell
        Order sell = limitOrderUser(Side.SELL, "100.00", 10, "user-A");
        book.submitOrder(sell);

        // user-A posts a matching buy — should be blocked
        Order buy = limitOrderUser(Side.BUY, "100.00", 10, "user-A");
        List<Trade> trades = book.submitOrder(buy);

        assertThat(trades).isEmpty();
    }

    // ------------------------------------------------------------------
    // Test 10: Snapshot accuracy after partial fill
    // ------------------------------------------------------------------
    @Test
    @DisplayName("Snapshot reflects correct quantities after a partial fill")
    void snapshotAccuracy() {
        book.submitOrder(limitOrder(Side.SELL, "100.00", 20));
        book.submitOrder(limitOrder(Side.BUY,  "100.00", 15));  // partial fill, 5 remain

        OrderBookSnapshot snap = book.snapshot(10);

        assertThat(snap.asks()).hasSize(1);
        assertThat(snap.asks().get(0).totalQty()).isEqualTo(5);
        assertThat(snap.lastTradePrice()).isEqualByComparingTo("100.00");
        assertThat(snap.lastTradeQty()).isEqualTo(15);
        assertThat(snap.bids()).isEmpty();
    }
}
