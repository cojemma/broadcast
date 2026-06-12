package com.broadcast.app.mesh

/**
 * In-memory dedup of recently seen message ids, shielding the relay path (and
 * the database) from flood echoes: in mesh flooding every message normally
 * arrives once per connected neighbor.
 *
 * Entries expire after [expiryMs] (Plan: 10 minutes) and the map is LRU-capped
 * at [maxEntries] so adversarial id churn cannot grow memory without bound.
 * Only ids that passed verification should be marked — see MeshEngine — so an
 * attacker cannot pre-poison the cache with a forged frame to suppress a
 * future legitimate message.
 */
class SeenMessageCache(
    private val expiryMs: Long = DEFAULT_EXPIRY_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {

    private val seenAt = object : LinkedHashMap<String, Long>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun hasSeen(id: String, now: Long = System.currentTimeMillis()): Boolean {
        val markedAt = seenAt[id] ?: return false
        if (now - markedAt > expiryMs) {
            seenAt.remove(id)
            return false
        }
        return true
    }

    @Synchronized
    fun markSeen(id: String, now: Long = System.currentTimeMillis()) {
        seenAt[id] = now
    }

    companion object {
        const val DEFAULT_EXPIRY_MS = 10L * 60 * 1000
        const val DEFAULT_MAX_ENTRIES = 4096
    }
}
