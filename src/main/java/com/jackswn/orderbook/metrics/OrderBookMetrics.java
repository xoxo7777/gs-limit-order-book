package com.jackswn.orderbook.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Centralised metrics for the order book.
 *
 * Metrics published:
 *   order_submission_latency_nanos  - histogram/timer of end-to-end submit time
 *   trades_total{symbol}            - counter of executed trades per symbol
 *   order_book_depth{symbol, side}  - gauge of active price levels per side
 */
@Component
public class OrderBookMetrics {

    private final MeterRegistry registry;

    // Submission latency timer (records in nanoseconds)
    private final Timer submissionLatencyTimer;

    // Per-symbol trade counters
    private final ConcurrentHashMap<String, Counter> tradeCounters = new ConcurrentHashMap<>();

    // Per-symbol-side depth gauges backed by AtomicLong
    private final ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicLong> depthGauges
            = new ConcurrentHashMap<>();

    public OrderBookMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.submissionLatencyTimer = Timer.builder("order_submission_latency_nanos")
                .description("End-to-end latency of order submission including matching (nanoseconds)")
                .publishPercentiles(0.5, 0.95, 0.99, 0.999)
                .publishPercentileHistogram(true)
                .register(registry);
    }

    /**
     * Record how long a single order submission took.
     *
     * @param elapsedNanos elapsed time in nanoseconds
     */
    public void recordSubmissionLatency(long elapsedNanos) {
        submissionLatencyTimer.record(elapsedNanos, TimeUnit.NANOSECONDS);
    }

    /**
     * Increment the trade counter for {@code symbol} by {@code count}.
     */
    public void incrementTrades(String symbol, int count) {
        tradeCounters
                .computeIfAbsent(symbol, s -> Counter.builder("trades_total")
                        .description("Total number of trades executed")
                        .tag("symbol", s)
                        .register(registry))
                .increment(count);
    }

    /**
     * Update the depth gauge for a given symbol and side.
     *
     * @param symbol  trading symbol (e.g. "AAPL")
     * @param side    "BID" or "ASK"
     * @param levels  number of active price levels
     */
    public void updateDepth(String symbol, String side, long levels) {
        String key = symbol + "_" + side;
        depthGauges.computeIfAbsent(key, k -> {
            java.util.concurrent.atomic.AtomicLong gauge =
                    new java.util.concurrent.atomic.AtomicLong(0);
            registry.gauge("order_book_depth", java.util.List.of(
                    io.micrometer.core.instrument.Tag.of("symbol", symbol),
                    io.micrometer.core.instrument.Tag.of("side", side)
            ), gauge);
            return gauge;
        }).set(levels);
    }
}
