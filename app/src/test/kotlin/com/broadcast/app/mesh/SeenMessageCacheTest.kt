package com.broadcast.app.mesh

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeenMessageCacheTest {

    @Test
    fun `unseen id is not reported as seen`() {
        assertFalse(SeenMessageCache().hasSeen("id-1", now = 0))
    }

    @Test
    fun `marked id is seen until expiry`() {
        val cache = SeenMessageCache(expiryMs = 1_000L)
        cache.markSeen("id-1", now = 0)
        assertTrue(cache.hasSeen("id-1", now = 999))
        assertTrue(cache.hasSeen("id-1", now = 1_000))
        assertFalse(cache.hasSeen("id-1", now = 1_001))
    }

    @Test
    fun `re-marking refreshes expiry`() {
        val cache = SeenMessageCache(expiryMs = 1_000L)
        cache.markSeen("id-1", now = 0)
        cache.markSeen("id-1", now = 900)
        assertTrue(cache.hasSeen("id-1", now = 1_500))
    }

    @Test
    fun `entries are LRU-bounded`() {
        val cache = SeenMessageCache(expiryMs = 60_000L, maxEntries = 2)
        cache.markSeen("a", now = 0)
        cache.markSeen("b", now = 1)
        cache.markSeen("c", now = 2) // evicts "a"
        assertFalse(cache.hasSeen("a", now = 3))
        assertTrue(cache.hasSeen("b", now = 3))
        assertTrue(cache.hasSeen("c", now = 3))
    }
}
