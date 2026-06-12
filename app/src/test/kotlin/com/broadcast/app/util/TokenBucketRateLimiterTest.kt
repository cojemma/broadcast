package com.broadcast.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenBucketRateLimiterTest {

    @Test
    fun `burst up to capacity then blocks`() {
        val bucket = TokenBucketRateLimiter(capacity = 3.0, refillPerSecond = 0.0)
        assertTrue(bucket.tryAcquire(now = 0))
        assertTrue(bucket.tryAcquire(now = 0))
        assertTrue(bucket.tryAcquire(now = 0))
        assertFalse(bucket.tryAcquire(now = 0))
    }

    @Test
    fun `refills over time`() {
        val bucket = TokenBucketRateLimiter(capacity = 1.0, refillPerSecond = 1.0)
        assertTrue(bucket.tryAcquire(now = 0))
        assertFalse(bucket.tryAcquire(now = 500))   // 0.5 token accrued
        assertTrue(bucket.tryAcquire(now = 1_000))  // 1 token accrued
    }

    @Test
    fun `refill is capped at capacity`() {
        val bucket = TokenBucketRateLimiter(capacity = 2.0, refillPerSecond = 10.0)
        // Long idle would over-fill without the cap; only `capacity` is available.
        assertTrue(bucket.tryAcquire(now = 100_000))
        assertTrue(bucket.tryAcquire(now = 100_000))
        assertFalse(bucket.tryAcquire(now = 100_000))
    }
}
