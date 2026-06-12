package com.broadcast.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerKeyRateLimiterTest {

    @Test
    fun `allows up to maxEvents per window then blocks`() {
        val limiter = PerKeyRateLimiter(maxEvents = 3, windowMs = 1_000L)
        assertTrue(limiter.tryAcquire("key", now = 0))
        assertTrue(limiter.tryAcquire("key", now = 1))
        assertTrue(limiter.tryAcquire("key", now = 2))
        assertFalse(limiter.tryAcquire("key", now = 3))
    }

    @Test
    fun `window slides - old events expire`() {
        val limiter = PerKeyRateLimiter(maxEvents = 1, windowMs = 1_000L)
        assertTrue(limiter.tryAcquire("key", now = 0))
        assertFalse(limiter.tryAcquire("key", now = 500))
        assertTrue(limiter.tryAcquire("key", now = 1_001))
    }

    @Test
    fun `keys are limited independently`() {
        val limiter = PerKeyRateLimiter(maxEvents = 1, windowMs = 1_000L)
        assertTrue(limiter.tryAcquire("a", now = 0))
        assertTrue(limiter.tryAcquire("b", now = 0))
        assertFalse(limiter.tryAcquire("a", now = 1))
    }

    @Test
    fun `tracked keys are bounded by LRU eviction`() {
        val limiter = PerKeyRateLimiter(maxEvents = 1, windowMs = 10_000L, maxTrackedKeys = 2)
        assertTrue(limiter.tryAcquire("a", now = 0))
        assertTrue(limiter.tryAcquire("b", now = 1))
        assertTrue(limiter.tryAcquire("c", now = 2)) // evicts "a"
        // "a" was evicted, so its quota resets — bounded memory beats strictness.
        assertTrue(limiter.tryAcquire("a", now = 3))
    }
}
