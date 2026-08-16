package com.jackswn.orderbook.book;

import com.jackswn.orderbook.domain.Order;
import com.jackswn.orderbook.domain.OrderState;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;
import java.util.UUID;

/**
 * Global registry of all live orders keyed by orderId.
 * Provides O(1) lookup for cancellations without scanning the book.
 */
public class OrderRegistry {

    private final ConcurrentHashMap<UUID, OrderState> registry = new ConcurrentHashMap<>();

    public void register(OrderState state) {
        registry.put(state.getOrderId(), state);
    }

    public Optional<OrderState> find(UUID orderId) {
        return Optional.ofNullable(registry.get(orderId));
    }

    public void remove(UUID orderId) {
        registry.remove(orderId);
    }

    /**
     * Mark an order cancelled and remove it from the registry.
     * The PriceLevel queue still holds the OrderState reference; the matching
     * engine skips any OrderState whose isActive() == false.
     *
     * @return true if the order existed and was cancelled; false otherwise
     */
    public boolean cancel(UUID orderId) {
        OrderState state = registry.remove(orderId);
        if (state == null) return false;
        state.cancel();
        return true;
    }

    public int size() {
        return registry.size();
    }
}
