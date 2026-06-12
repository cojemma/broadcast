package com.broadcast.app.util

/**
 * Sliding-window rate limiter keyed by sender public key, used to bound how
 * many emergency-priority messages any single (verified) key can push through
 * this node per window. Must only be fed keys whose signature has already been
 * verified — limiting on unverified keys would let an attacker spend a
 * victim's quota by spoofing their key.
 *
 * Tracked keys are bounded by an LRU cap so an adversary minting fresh keys
 * cannot grow memory without limit; each fresh key still gets at most
 * [maxEvents] emergency messages per [windowMs] through this node.
 */
class PerKeyRateLimiter(
    private val maxEvents: Int = DEFAULT_MAX_EVENTS,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxTrackedKeys: Int = DEFAULT_MAX_TRACKED_KEYS,
) {

    private val eventsByKey = object : LinkedHashMap<String, MutableList<Long>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MutableList<Long>>): Boolean =
            size > maxTrackedKeys
    }

    /** Records and admits the event if the key is under its limit. */
    @Synchronized
    fun tryAcquire(key: String, now: Long = System.currentTimeMillis()): Boolean {
        val cutoff = now - windowMs
        val events = eventsByKey.getOrPut(key) { mutableListOf() }
        events.removeAll { it < cutoff }
        if (events.size >= maxEvents) return false
        events.add(now)
        return true
    }

    companion object {
        const val DEFAULT_MAX_EVENTS = 3
        const val DEFAULT_WINDOW_MS = 10L * 60 * 1000
        const val DEFAULT_MAX_TRACKED_KEYS = 256
    }
}
