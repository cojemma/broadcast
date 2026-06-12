package com.broadcast.app.util

import kotlin.math.min

/**
 * Global (not per-key) token bucket, used to cap the *aggregate* rate at which
 * this node accepts and relays messages — the defense against a Sybil flood
 * where an attacker mints unlimited fresh keys to dodge per-key limits
 * (SECURITY_RISKS R8/R9).
 *
 * [capacity] tokens allow short legitimate bursts; the bucket refills at
 * [refillPerSecond]. Under a flood the bucket empties and excess traffic is
 * dropped, protecting relays' batteries and bandwidth.
 *
 * Tradeoff (documented, not hidden): a global cap can be filled by an attacker
 * to starve legitimate traffic. This limiter is therefore applied only to
 * normal-priority traffic; emergency traffic is NOT globally capped (so a
 * normal-priority flood cannot starve emergencies), and official keys bypass
 * it entirely — see [com.broadcast.app.mesh.FloodGuard].
 */
class TokenBucketRateLimiter(
    private val capacity: Double,
    private val refillPerSecond: Double,
) {

    private var tokens: Double = capacity
    private var lastRefillAt: Long = Long.MIN_VALUE

    @Synchronized
    fun tryAcquire(now: Long = System.currentTimeMillis()): Boolean {
        if (lastRefillAt == Long.MIN_VALUE) lastRefillAt = now
        val elapsedMs = now - lastRefillAt
        if (elapsedMs > 0) {
            tokens = min(capacity, tokens + elapsedMs / 1000.0 * refillPerSecond)
            lastRefillAt = now
        }
        if (tokens >= 1.0) {
            tokens -= 1.0
            return true
        }
        return false
    }
}
