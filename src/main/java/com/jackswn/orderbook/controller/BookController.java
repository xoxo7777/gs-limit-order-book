package com.jackswn.orderbook.controller;

import com.jackswn.orderbook.domain.OrderBookSnapshot;
import com.jackswn.orderbook.domain.PriceLevelSummary;
import com.jackswn.orderbook.service.OrderBookService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/book")
public class BookController {

    private final OrderBookService service;

    public BookController(OrderBookService service) {
        this.service = service;
    }

    /**
     * GET /book/{symbol}/snapshot
     * Full order book snapshot (default 50 levels per side).
     */
    @GetMapping("/{symbol}/snapshot")
    public ResponseEntity<Map<String, Object>> snapshot(
            @PathVariable String symbol,
            @RequestParam(defaultValue = "50") int levels) {

        OrderBookSnapshot snap = service.getSnapshot(symbol, levels);
        return ResponseEntity.ok(snapshotToMap(snap));
    }

    /**
     * GET /book/{symbol}/depth?levels=10
     * Top-N levels on each side.
     */
    @GetMapping("/{symbol}/depth")
    public ResponseEntity<Map<String, Object>> depth(
            @PathVariable String symbol,
            @RequestParam(defaultValue = "10") int levels) {

        if (levels < 1 || levels > 500) {
            throw new IllegalArgumentException("levels must be between 1 and 500");
        }
        OrderBookSnapshot snap = service.getSnapshot(symbol, levels);
        return ResponseEntity.ok(snapshotToMap(snap));
    }

    // ------------------------------------------------------------------

    private Map<String, Object> snapshotToMap(OrderBookSnapshot snap) {
        return Map.of(
                "symbol",         snap.symbol(),
                "bids",           snap.bids().stream().map(this::levelToMap).toList(),
                "asks",           snap.asks().stream().map(this::levelToMap).toList(),
                "lastTradePrice", snap.lastTradePrice() != null
                        ? snap.lastTradePrice().toPlainString() : null,
                "lastTradeQty",   snap.lastTradeQty(),
                "timestamp",      snap.timestamp()
        );
    }

    private Map<String, Object> levelToMap(PriceLevelSummary s) {
        return Map.of(
                "price",      s.price().toPlainString(),
                "totalQty",   s.totalQty(),
                "orderCount", s.orderCount()
        );
    }
}
