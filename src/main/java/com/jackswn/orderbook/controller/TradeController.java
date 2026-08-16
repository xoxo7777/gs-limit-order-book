package com.jackswn.orderbook.controller;

import com.jackswn.orderbook.domain.Trade;
import com.jackswn.orderbook.service.OrderBookService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/trades")
public class TradeController {

    private final OrderBookService service;

    public TradeController(OrderBookService service) {
        this.service = service;
    }

    /**
     * GET /trades/{symbol}?limit=50
     * Returns the most recent trades for a symbol (up to last 1000 are retained).
     */
    @GetMapping("/{symbol}")
    public ResponseEntity<List<Map<String, Object>>> getTrades(
            @PathVariable String symbol,
            @RequestParam(defaultValue = "50") int limit) {

        if (limit < 1 || limit > 1000) {
            throw new IllegalArgumentException("limit must be between 1 and 1000");
        }

        List<Trade> trades = service.getRecentTrades(symbol, limit);

        List<Map<String, Object>> result = trades.stream().map(t -> Map.<String, Object>of(
                "tradeId",     t.tradeId().toString(),
                "symbol",      t.symbol(),
                "buyOrderId",  t.buyOrderId().toString(),
                "sellOrderId", t.sellOrderId().toString(),
                "price",       t.price().toPlainString(),
                "quantity",    t.quantity(),
                "timestamp",   t.timestamp()
        )).toList();

        return ResponseEntity.ok(result);
    }
}
