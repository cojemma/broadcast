package com.broadcast.app.util

/** Enforces a minimum interval between non-emergency sends. */
class RateLimiter(private val minIntervalMs: Long = 3_000L) {

    @Volatile
    private var lastSentAt: Long = 0L

    fun canSend(now: Long = System.currentTimeMillis()): Boolean =
        now - lastSentAt >= minIntervalMs

    fun recordSend(now: Long = System.currentTimeMillis()) {
        lastSentAt = now
    }
}

const val MAX_MESSAGE_LENGTH = 280
