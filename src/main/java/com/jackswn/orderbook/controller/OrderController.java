package com.jackswn.orderbook.controller;

import com.jackswn.orderbook.domain.Order;
import com.jackswn.orderbook.domain.Trade;
import com.jackswn.orderbook.exception.OrderNotFoundException;
import com.jackswn.orderbook.service.OrderBookService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderBookService service;

    public OrderController(OrderBookService service) {
        this.service = service;
    }

    /**
     * POST /orders
     * Submit a new LIMIT or MARKET order.
     *
     * Request body:
     * {
     *   "symbol":   "AAPL",
     *   "side":     "BUY" | "SELL",
     *   "type":     "LIMIT" | "MARKET",
     *   "price":    "150.25",   // required for LIMIT
     *   "quantity": 100,
     *   "userId":   "trader-1"  // optional; used for self-trade prevention
     * }
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> submitOrder(
            @RequestBody Map<String, Object> body) {

        String symbol   = required(body, "symbol");
        String sideStr  = required(body, "side");
        String typeStr  = required(body, "type");
        long quantity   = Long.parseLong(required(body, "quantity"));
        String userId   = (String) body.get("userId");

        Order.Side side = Order.Side.valueOf(sideStr.toUpperCase());
        Order.OrderType type = Order.OrderType.valueOf(typeStr.toUpperCase());

        BigDecimal price = null;
        if (body.containsKey("price") && body.get("price") != null) {
            price = new BigDecimal(body.get("price").toString());
        }

        Order order = new Order(
                UUID.randomUUID(),
                symbol,
                side,
                type,
                price,
                quantity,
                System.nanoTime(),
                userId
        );

        List<Trade> trades = service.submitOrder(order);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "orderId", order.orderId().toString(),
                "symbol",  order.symbol(),
                "status",  trades.isEmpty() ? "OPEN" : (order.quantity() == trades.stream()
                        .mapToLong(Trade::quantity).sum() ? "FILLED" : "PARTIAL"),
                "tradesExecuted", trades.size(),
                "trades", trades.stream().map(this::tradeToMap).toList()
        ));
    }

    /**
     * DELETE /orders/{orderId}?symbol=AAPL
     */
    @DeleteMapping("/{orderId}")
    public ResponseEntity<Map<String, Object>> cancelOrder(
            @PathVariable UUID orderId,
            @RequestParam String symbol) {
        service.cancelOrder(orderId, symbol);
        return ResponseEntity.ok(Map.of(
                "orderId", orderId.toString(),
                "status", "CANCELLED"
        ));
    }

    /**
     * GET /orders/{orderId}?symbol=AAPL
     * Returns the current status of an order from the registry.
     * After a fill or cancel, the order may not be in the registry.
     */
    @GetMapping("/{orderId}")
    public ResponseEntity<Map<String, String>> getOrder(
            @PathVariable UUID orderId,
            @RequestParam String symbol) {
        // Minimal implementation — look up via recent trades or throw not-found
        // Full per-order state would require exposing OrderRegistry from the service
        // For now, we reflect that look-up support is limited post-fill.
        throw new OrderNotFoundException(orderId);
    }

    // ------------------------------------------------------------------

    private String required(Map<String, Object> body, String key) {
        Object val = body.get(key);
        if (val == null) throw new IllegalArgumentException("Missing required field: " + key);
        return val.toString();
    }

    private Map<String, Object> tradeToMap(Trade t) {
        return Map.of(
                "tradeId",     t.tradeId().toString(),
                "symbol",      t.symbol(),
                "buyOrderId",  t.buyOrderId().toString(),
                "sellOrderId", t.sellOrderId().toString(),
                "price",       t.price().toPlainString(),
                "quantity",    t.quantity(),
                "timestamp",   t.timestamp()
        );
    }
}
