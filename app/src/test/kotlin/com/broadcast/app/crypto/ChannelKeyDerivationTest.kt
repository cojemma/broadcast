package com.broadcast.app.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelKeyDerivationTest {

    @Test
    fun `same name and password converge on same channel id and key`() {
        assertEquals(
            ChannelKeyDerivation.deriveChannelId("救援頻道"),
            ChannelKeyDerivation.deriveChannelId("救援頻道"),
        )
        assertTrue(
            ChannelKeyDerivation.deriveKey("救援頻道", "pw123".toCharArray())
                .contentEquals(ChannelKeyDerivation.deriveKey("救援頻道", "pw123".toCharArray()))
        )
    }

    @Test
    fun `different name or password yields different id or key`() {
        assertNotEquals(
            ChannelKeyDerivation.deriveChannelId("a"),
            ChannelKeyDerivation.deriveChannelId("b"),
        )
        val k1 = ChannelKeyDerivation.deriveKey("a", "pw1".toCharArray())
        val k2 = ChannelKeyDerivation.deriveKey("a", "pw2".toCharArray())
        assertTrue(!k1.contentEquals(k2))
    }

    @Test
    fun `encrypt decrypt round trip`() {
        val key = ChannelKeyDerivation.deriveKey("ch", "pw".toCharArray())
        val id = ChannelKeyDerivation.deriveChannelId("ch")
        val ct = ChannelKeyDerivation.encrypt(key, id, "緊急:北區需要飲用水")
        assertEquals("緊急:北區需要飲用水", ChannelKeyDerivation.decrypt(key, id, ct))
    }

    @Test
    fun `wrong key fails to decrypt`() {
        val id = ChannelKeyDerivation.deriveChannelId("ch")
        val ct = ChannelKeyDerivation.encrypt(
            ChannelKeyDerivation.deriveKey("ch", "right".toCharArray()), id, "secret",
        )
        assertNull(ChannelKeyDerivation.decrypt(ChannelKeyDerivation.deriveKey("ch", "wrong".toCharArray()), id, ct))
    }

    @Test
    fun `tampered ciphertext fails authentication`() {
        val key = ChannelKeyDerivation.deriveKey("ch", "pw".toCharArray())
        val id = ChannelKeyDerivation.deriveChannelId("ch")
        val ct = ChannelKeyDerivation.encrypt(key, id, "secret").toCharArray()
        ct[ct.size - 5] = if (ct[ct.size - 5] == 'A') 'B' else 'A'
        assertNull(ChannelKeyDerivation.decrypt(key, id, String(ct)))
        assertNull(ChannelKeyDerivation.decrypt(key, id, "not base64!!"))
    }

    @Test
    fun `ciphertext is bound to its channel id`() {
        // Same password on two channel names → different keys already, but even
        // with an identical key a ciphertext must not replay across channels
        // because channelId is GCM associated data.
        val key = ChannelKeyDerivation.deriveKey("ch", "pw".toCharArray())
        val ct = ChannelKeyDerivation.encrypt(key, "ch-aaaa", "secret")
        assertNull(ChannelKeyDerivation.decrypt(key, "ch-bbbb", ct))
    }

    @Test
    fun `random IV - same plaintext encrypts differently each time`() {
        val key = ChannelKeyDerivation.deriveKey("ch", "pw".toCharArray())
        val id = ChannelKeyDerivation.deriveChannelId("ch")
        assertNotEquals(
            ChannelKeyDerivation.encrypt(key, id, "same"),
            ChannelKeyDerivation.encrypt(key, id, "same"),
        )
    }
}
