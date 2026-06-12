package com.broadcast.app.mesh

import com.broadcast.app.util.MAX_MESSAGE_LENGTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WireMessageTest {

    private fun wire(
        v: Int = WireMessage.WIRE_VERSION,
        id: String = "id-1",
        channelId: String = "public",
        nickname: String = "alice",
        publicKey: String = "PUBKEY",
        timestamp: Long = 1_000L,
        priority: Int = 0,
        isEncrypted: Boolean = false,
        ttl: Int = WireMessage.DEFAULT_TTL,
        content: String = "hello",
        signature: String = "U0lH",
    ) = WireMessage(
        v = v,
        id = id,
        channelId = channelId,
        nickname = nickname,
        publicKey = publicKey,
        timestamp = timestamp,
        priority = priority,
        isEncrypted = isEncrypted,
        ttl = ttl,
        content = content,
        signature = signature,
    )

    @Test
    fun `encode decode round trip`() {
        val original = wire()
        assertEquals(original, WireMessage.decode(original.encode()))
    }

    @Test
    fun `decode rejects garbage, empty, and oversized frames`() {
        assertNull(WireMessage.decode(ByteArray(0)))
        assertNull(WireMessage.decode("not json".toByteArray()))
        assertNull(WireMessage.decode("""{"id":"x"}""".toByteArray()))
        assertNull(WireMessage.decode(ByteArray(WireMessage.MAX_WIRE_BYTES + 1)))
    }

    @Test
    fun `decode tolerates unknown fields from newer builds`() {
        val json = """{"v":1,"id":"id-1","channelId":"public","nickname":"alice",
            "publicKey":"PUBKEY","timestamp":1000,"priority":0,"content":"hello",
            "signature":"U0lH","futureField":"x"}"""
        assertEquals(wire(), WireMessage.decode(json.toByteArray()))
    }

    @Test
    fun `structural validation enforces bounds`() {
        assertTrue(wire().isStructurallyValid())
        assertFalse(wire(v = 2).isStructurallyValid())
        assertFalse(wire(id = "").isStructurallyValid())
        assertFalse(wire(nickname = " ").isStructurallyValid())
        assertFalse(wire(nickname = "x".repeat(WireMessage.MAX_NICKNAME_LENGTH + 1)).isStructurallyValid())
        assertFalse(wire(publicKey = "").isStructurallyValid())
        assertFalse(wire(signature = "").isStructurallyValid())
        assertFalse(wire(priority = 2).isStructurallyValid())
        assertFalse(wire(priority = -1).isStructurallyValid())
        assertFalse(wire(ttl = 0).isStructurallyValid())
        assertFalse(wire(ttl = WireMessage.MAX_TTL + 1).isStructurallyValid())
        assertTrue(wire(ttl = 1).isStructurallyValid())
        assertFalse(wire(content = "").isStructurallyValid())
        assertFalse(wire(content = "x".repeat(MAX_MESSAGE_LENGTH + 1)).isStructurallyValid())
    }
}
