package com.broadcast.app.mesh

import com.broadcast.app.data.local.PRIORITY_EMERGENCY
import com.broadcast.app.util.PerKeyRateLimiter
import com.broadcast.app.util.TokenBucketRateLimiter

/**
 * Inbound/relay flood control (SECURITY_RISKS R8/R9/R10), applied AFTER
 * signature verification so an attacker cannot spend a victim's quota by
 * spoofing their key.
 *
 * Layered by priority class so the two failure modes don't bleed into each
 * other:
 *
 *  - Normal priority: per-key limit + a global token bucket. The global cap is
 *    what actually stops a Sybil flood (unlimited minted keys each pass their
 *    own per-key check, but the aggregate bucket drains). Closes R8 — previously
 *    normal-priority relay had NO rate limit at all.
 *  - Emergency priority: per-key limit only, NO global cap. A global emergency
 *    cap would let an attacker fill it to starve real emergencies, so we accept
 *    a bounded per-key emergency rate instead. Real authorities use official
 *    keys, which bypass all limits.
 *
 * Official keys are fully exempt: their authenticity is established by the
 * pre-provisioned key, so rate-limiting them would only hurt legitimate
 * broadcasts.
 *
 * Failure ordering: per-key is checked (and consumed) before the global bucket,
 * so a key already over its own limit never touches the shared bucket — an
 * attacker cannot drain the global bucket using a single over-limit key.
 */
class FloodGuard(
    private val emergencyPerKey: PerKeyRateLimiter = PerKeyRateLimiter(
        maxEvents = 3,
        windowMs = 10L * 60 * 1000,
    ),
    private val normalPerKey: PerKeyRateLimiter = PerKeyRateLimiter(
        maxEvents = 30,
        windowMs = 60L * 1000,
    ),
    // Defaults are conservative starting points; tune against real multi-device
    // mesh density before deployment.
    private val normalGlobal: TokenBucketRateLimiter = TokenBucketRateLimiter(
        capacity = 300.0,
        refillPerSecond = 5.0,
    ),
) {

    /** True if the message may be stored and relayed; false if rate-limited. */
    fun admit(publicKey: String, priority: Int, isOfficial: Boolean, now: Long): Boolean {
        if (isOfficial) return true
        if (priority == PRIORITY_EMERGENCY) {
            return emergencyPerKey.tryAcquire(publicKey, now)
        }
        if (!normalPerKey.tryAcquire(publicKey, now)) return false
        return normalGlobal.tryAcquire(now)
    }
}
