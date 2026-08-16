package com.jackswn.orderbook.book;

import com.jackswn.orderbook.domain.*;
import com.jackswn.orderbook.domain.Order.Side;
import com.jackswn.orderbook.domain.Order.OrderType;

import java.math.BigDecimal;
import java.util.*;

/**
 * Pure matching logic. Operates on the live bid/ask maps provided by {@link OrderBook}.
 * All calls come from within an already-held lock on the OrderBook.
 */
public class MatchingEngine {

    /**
     * Match an incoming order against the opposite side of the book.
     *
     * @param incoming    mutable state for the incoming order
     * @param oppositeSide  the TreeMap representing the opposite side (asks for BUY, bids for SELL)
     * @param selfTrade   whether to prevent self-trades (same userId)
     * @return list of trades generated
     */
    public List<Trade> match(
            OrderState incoming,
            TreeMap<BigDecimal, PriceLevel> oppositeSide,
            boolean selfTrade
    ) {
        List<Trade> trades = new ArrayList<>();
        Iterator<Map.Entry<BigDecimal, PriceLevel>> levelIterator =
                oppositeSide.entrySet().iterator();

        while (levelIterator.hasNext() && incoming.getRemainingQty() > 0) {
            Map.Entry<BigDecimal, PriceLevel> entry = levelIterator.next();
            BigDecimal levelPrice = entry.getKey();
            PriceLevel level = entry.getValue();

            // Price-crossing check for LIMIT orders
            if (incoming.getOrder().type() == OrderType.LIMIT) {
                if (incoming.getSide() == Side.BUY
                        && levelPrice.compareTo(incoming.getPrice()) > 0) break;
                if (incoming.getSide() == Side.SELL
                        && levelPrice.compareTo(incoming.getPrice()) < 0) break;
            }
            // MARKET orders always match at available price

            // Fill from this level's time-ordered queue
            Iterator<OrderState> orderIterator = level.getOrders().iterator();
            while (orderIterator.hasNext() && incoming.getRemainingQty() > 0) {
                OrderState resting = orderIterator.next();

                // Skip stale entries (cancelled while in the queue)
                if (!resting.isActive()) {
                    orderIterator.remove();
                    continue;
                }

                // Self-trade prevention: skip if same user
                if (selfTrade
                        && incoming.getUserId() != null
                        && incoming.getUserId().equals(resting.getUserId())) {
                    continue;
                }

                long fillQty = Math.min(incoming.getRemainingQty(), resting.getRemainingQty());
                BigDecimal tradePrice = levelPrice; // resting order's price

                UUID buyId  = incoming.getSide() == Side.BUY
                        ? incoming.getOrderId() : resting.getOrderId();
                UUID sellId = incoming.getSide() == Side.SELL
                        ? incoming.getOrderId() : resting.getOrderId();

                Trade trade = new Trade(
                        UUID.randomUUID(),
                        incoming.getSymbol(),
                        buyId,
                        sellId,
                        tradePrice,
                        fillQty,
                        System.nanoTime()
                );
                trades.add(trade);

                incoming.fill(fillQty);
                resting.fill(fillQty);

                if (resting.isFilled()) {
                    orderIterator.remove();
                }
            }

            if (level.isEmpty()) {
                levelIterator.remove();
            }
        }

        return trades;
    }
}
