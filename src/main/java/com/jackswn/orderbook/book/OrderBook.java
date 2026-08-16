package com.jackswn.orderbook.book;

import com.jackswn.orderbook.domain.*;
import com.jackswn.orderbook.domain.Order.Side;
import com.jackswn.orderbook.domain.Order.OrderType;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ArrayDeque;

/**
 * Single-symbol limit order book.
 *
 * Data structures:
 *  - bids: TreeMap with reversed (descending) comparator — highest bid is first
 *  - asks: TreeMap with natural (ascending) comparator — lowest ask is first
 *
 * All public methods are synchronised on {@code this} to guarantee
 * price-time priority under concurrent access.
 */
public class OrderBook {

    private static final int MAX_TRADE_HISTORY = 1000;

    private final String symbol;
    private final TreeMap<BigDecimal, PriceLevel> bids;
    private final TreeMap<BigDecimal, PriceLevel> asks;
    private final OrderRegistry registry;
    private final MatchingEngine engine;

    // Circular buffer of recent trades (protected by the instance lock)
    private final ArrayDeque<Trade> recentTrades = new ArrayDeque<>(MAX_TRADE_HISTORY);

    private volatile BigDecimal lastTradePrice = BigDecimal.ZERO;
    private volatile long lastTradeQty = 0;

    public OrderBook(String symbol, OrderRegistry registry, MatchingEngine engine) {
        this.symbol  = symbol;
        this.registry = registry;
        this.engine  = engine;
        // bids: descending — best (highest) bid is first entry
        this.bids = new TreeMap<>(Comparator.reverseOrder());
        // asks: ascending — best (lowest) ask is first entry
        this.asks = new TreeMap<>();
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /**
     * Submit an order. Returns any trades that resulted from matching.
     * The incoming order is registered in the {@link OrderRegistry} for cancel support.
     */
    public synchronized List<Trade> submitOrder(Order order) {
        if (order.type() == OrderType.CANCEL) {
            throw new IllegalArgumentException("Use cancelOrder() for CANCEL type orders");
        }

        OrderState state = new OrderState(order);
        registry.register(state);

        TreeMap<BigDecimal, PriceLevel> oppositeSide =
                order.side() == Side.BUY ? asks : bids;

        List<Trade> trades = engine.match(state, oppositeSide, true);

        // Record trades
        for (Trade t : trades) {
            recordTrade(t);
        }

        // Rest unfilled LIMIT quantity on own side
        if (order.type() == OrderType.LIMIT && state.getRemainingQty() > 0 && state.isActive()) {
            addToBook(state);
        } else if (state.isFilled() || order.type() == OrderType.MARKET) {
            // Fully filled or MARKET — remove from registry (nothing resting)
            registry.remove(order.orderId());
        }

        return trades;
    }

    /**
     * Cancel an order by ID. Returns true if the order was found and cancelled.
     */
    public synchronized boolean cancelOrder(UUID orderId) {
        return registry.cancel(orderId);
        // The stale entry in the PriceLevel queue will be skipped/removed lazily
        // by the matching engine on next iteration.
    }

    /**
     * Build a point-in-time snapshot. Skips cancelled/filled entries lazily.
     */
    public synchronized OrderBookSnapshot snapshot(int maxLevels) {
        List<PriceLevelSummary> bidSummaries = summarise(bids, maxLevels);
        List<PriceLevelSummary> askSummaries = summarise(asks, maxLevels);
        return new OrderBookSnapshot(
                symbol,
                bidSummaries,
                askSummaries,
                lastTradePrice,
                lastTradeQty,
                System.nanoTime()
        );
    }

    /** Returns an unmodifiable copy of recent trades (up to last 1000). */
    public synchronized List<Trade> recentTrades(int limit) {
        List<Trade> all = new ArrayList<>(recentTrades);
        int from = Math.max(0, all.size() - limit);
        return Collections.unmodifiableList(all.subList(from, all.size()));
    }

    public String getSymbol() {
        return symbol;
    }

    // ------------------------------------------------------------------
    // Private helpers
    // ------------------------------------------------------------------

    private void addToBook(OrderState state) {
        TreeMap<BigDecimal, PriceLevel> ownSide =
                state.getSide() == Side.BUY ? bids : asks;
        PriceLevel level = ownSide.computeIfAbsent(
                state.getPrice(), PriceLevel::new);
        level.addOrder(state);
    }

    private void recordTrade(Trade trade) {
        if (recentTrades.size() == MAX_TRADE_HISTORY) {
            recentTrades.pollFirst();
        }
        recentTrades.addLast(trade);
        lastTradePrice = trade.price();
        lastTradeQty   = trade.quantity();
    }

    private List<PriceLevelSummary> summarise(
            TreeMap<BigDecimal, PriceLevel> side, int maxLevels) {
        List<PriceLevelSummary> result = new ArrayList<>();
        for (Map.Entry<BigDecimal, PriceLevel> entry : side.entrySet()) {
            if (result.size() >= maxLevels) break;
            PriceLevel level = entry.getValue();
            // Compute totals counting only active orders
            long qty = 0;
            int count = 0;
            for (OrderState s : level.getOrders()) {
                if (s.isActive()) {
                    qty += s.getRemainingQty();
                    count++;
                }
            }
            if (count > 0) {
                result.add(new PriceLevelSummary(entry.getKey(), qty, count));
            }
        }
        return result;
    }
}
