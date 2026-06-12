package com.broadcast.app.mesh

import com.broadcast.app.crypto.ChannelCipher
import com.broadcast.app.crypto.OfficialKeys
import java.util.Base64
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Decrypts only channel "ch-known"; mimics a device holding one channel key. */
private class FakeChannelCipher : ChannelCipher {
    override fun hasKey(channelId: String): Boolean = channelId == "ch-known"
    override fun encrypt(channelId: String, plaintext: String): String? =
        if (hasKey(channelId)) "enc($plaintext)" else null
    override fun decrypt(channelId: String, ciphertextBase64: String): String? =
        if (hasKey(channelId)) ciphertextBase64.removeSurrounding("enc(", ")") else null
}

class EncryptedChannelProcessingTest {

    private val now = 1_700_000_000_000L
    private val messageDao = FakeMessageDao()

    private fun processor() = IncomingMessageProcessor(
        messageDao = messageDao,
        trustedIdentityDao = FakeTrustedIdentityDao(),
        verifier = fakeVerifier,
        fingerprintOf = { "fp:$it" },
        officialKeys = OfficialKeys(emptyList()),
        channelCipher = FakeChannelCipher(),
    )

    private fun encryptedWire(channelId: String, ciphertext: String) = WireMessage(
        id = "id-1",
        channelId = channelId,
        nickname = "alice",
        publicKey = "KEY_A",
        timestamp = now,
        priority = 0,
        isEncrypted = true,
        content = ciphertext,
        signature = Base64.getEncoder().encodeToString("sig:KEY_A".toByteArray()),
    )

    @Test
    fun `with key - content is decrypted for display`() = runTest {
        val result = processor().process(encryptedWire("ch-known", "enc(hello)"), now)
        val accepted = result as InboundResult.Accepted
        assertEquals("hello", accepted.message.content)
        assertTrue(accepted.message.isEncrypted)
        assertTrue(accepted.shouldRelay)
    }

    @Test
    fun `without key - stored blank but still accepted and relayable`() = runTest {
        val result = processor().process(encryptedWire("ch-unknown", "enc(hello)"), now)
        val accepted = result as InboundResult.Accepted
        assertEquals("", accepted.message.content)
        assertTrue(accepted.message.isEncrypted)
        // Relay must not require decryption — mesh carries ciphertext as-is.
        assertTrue(accepted.shouldRelay)
    }

    @Test
    fun `encrypted content gets the larger length cap`() = runTest {
        val longCiphertext = "x".repeat(WireMessage.MAX_ENCRYPTED_CONTENT_LENGTH)
        val ok = processor().process(encryptedWire("ch-unknown", longCiphertext), now)
        assertTrue(ok is InboundResult.Accepted)

        val tooLong = "x".repeat(WireMessage.MAX_ENCRYPTED_CONTENT_LENGTH + 1)
        val rejected = processor().process(
            encryptedWire("ch-unknown", tooLong).copy(id = "id-2"), now,
        )
        assertEquals(InboundResult.Rejected(RejectReason.MALFORMED), rejected)
    }
}
