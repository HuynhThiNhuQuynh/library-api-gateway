/*
 * Vai trò: kiểm thử giới hạn request bằng đồng hồ giả; không sleep 60 giây.
 */
package com.libhub.gateway.operations;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FixedWindowRateLimiterTests {
    @Test
    void limitsAuthAndGeneralSeparatelyAndResetsWindow() {
        AtomicLong clock = new AtomicLong(0);
        var limiter = new FixedWindowRateLimiter(3, 1, 10, clock::get);
        assertTrue(limiter.acquire("peer-a", true).allowed());
        var blocked = limiter.acquire("peer-a", true);
        assertFalse(blocked.allowed());
        assertEquals(60, blocked.retryAfter());
        assertTrue(limiter.acquire("peer-a", false).allowed());
        assertTrue(limiter.acquire("peer-a", false).allowed());
        assertFalse(limiter.acquire("peer-a", false).allowed());
        assertTrue(limiter.acquire("peer-b", true).allowed());
        clock.addAndGet(TimeUnit.SECONDS.toNanos(59));
        assertEquals(1, limiter.acquire("peer-a", false).retryAfter());
        clock.addAndGet(TimeUnit.SECONDS.toNanos(1));
        assertTrue(limiter.acquire("peer-a", true).allowed());
    }

    @Test
    void boundedClientMapDoesNotEvictExistingCounter() {
        AtomicLong clock = new AtomicLong(0);
        var limiter = new FixedWindowRateLimiter(2, 1, 1, clock::get);
        assertTrue(limiter.acquire("peer-a", true).allowed());
        assertFalse(limiter.acquire("peer-b", false).allowed());
        assertFalse(limiter.acquire("peer-a", true).allowed());
        assertTrue(limiter.acquire("peer-a", false).allowed());
        clock.addAndGet(TimeUnit.MINUTES.toNanos(1));
        assertTrue(limiter.acquire("peer-b", true).allowed());
    }
}
