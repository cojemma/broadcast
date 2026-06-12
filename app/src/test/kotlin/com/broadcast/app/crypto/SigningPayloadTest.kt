package com.broadcast.app.crypto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SigningPayloadTest {

    private fun payload(
        id: String = "id-1",
        channelId: String = "public",
        nickname: String = "alice",
        publicKey: String = "PUBKEY",
        timestamp: Long = 1_000L,
        priority: Int = 0,
        isEncrypted: Boolean = false,
        content: String = "hello",
    ): ByteArray =
        SigningPayload.of(id, channelId, nickname, publicKey, timestamp, priority, isEncrypted, content)

    @Test
    fun `same inputs produce identical bytes`() {
        assertTrue(payload().contentEquals(payload()))
    }

    @Test
    fun `every field is bound by the signature`() {
        val base = payload()
        assertFalse(base.contentEquals(payload(id = "id-2")))
        assertFalse(base.contentEquals(payload(channelId = "other")))
        assertFalse(base.contentEquals(payload(nickname = "bob")))
        assertFalse(base.contentEquals(payload(publicKey = "OTHERKEY")))
        assertFalse(base.contentEquals(payload(timestamp = 2_000L)))
        assertFalse(base.contentEquals(payload(priority = 1)))
        assertFalse(base.contentEquals(payload(isEncrypted = true)))
        assertFalse(base.contentEquals(payload(content = "hello!")))
    }

    @Test
    fun `length prefixing prevents field boundary shifting`() {
        // Without length prefixes, ("ab","c") and ("a","bc") would concatenate
        // to the same bytes and one signature would cover both messages.
        val a = payload(nickname = "ab", publicKey = "c")
        val b = payload(nickname = "a", publicKey = "bc")
        assertFalse(a.contentEquals(b))
    }
}
