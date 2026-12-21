/*
 * Vai trò: giới hạn request một instance, theo địa chỉ peer.
 * Cửa sổ cố định 60 giây; bộ nhớ hữu hạn, không loại client đang bị giới hạn.
 * Dùng đồng hồ đơn điệu để không bị ảnh hưởng bởi chỉnh giờ hệ thống.
 */
package com.libhub.gateway.operations;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

final class FixedWindowRateLimiter {
    private static final long WINDOW = TimeUnit.MINUTES.toNanos(1);
    private final int generalLimit, authLimit, maxClients;
    private final LongSupplier clock;
    private final Map<String, Counter> counters = new HashMap<>();
    private long start;

    FixedWindowRateLimiter(int generalLimit, int authLimit, int maxClients, LongSupplier clock) {
        this.generalLimit = generalLimit;
        this.authLimit = authLimit;
        this.maxClients = maxClients;
        this.clock = clock;
        this.start = clock.getAsLong();
    }

    // Chỉ đồng bộ đoạn truy cập bộ đếm ngắn, không IO hay chờ downstream.
    synchronized Decision acquire(String peer, boolean authenticationRoute) {
        long elapsed = clock.getAsLong() - start;
        if (elapsed >= WINDOW) {
            counters.clear();
            start = clock.getAsLong();
            elapsed = 0;
        }
        long retryAfter = Math.max(1L, (WINDOW - elapsed + 999_999_999L) / 1_000_000_000L);
        Counter counter = counters.get(peer);
        if (counter == null) {
            if (counters.size() >= maxClients) return new Decision(false, retryAfter);
            counter = new Counter();
            counters.put(peer, counter);
        }
        if (counter.general >= generalLimit || (authenticationRoute && counter.auth >= authLimit)) {
            return new Decision(false, retryAfter);
        }
        counter.general++;
        if (authenticationRoute) counter.auth++;
        return new Decision(true, 0);
    }

    private static class Counter { int general, auth; }
    record Decision(boolean allowed, long retryAfter) {}
}
