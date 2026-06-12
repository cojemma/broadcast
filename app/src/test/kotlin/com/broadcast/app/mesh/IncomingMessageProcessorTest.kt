package com.broadcast.app.mesh

import com.broadcast.app.crypto.OfficialKeys
import com.broadcast.app.data.local.PRIORITY_EMERGENCY
import com.broadcast.app.util.PerKeyRateLimiter
import com.broadcast.app.util.TokenBucketRateLimiter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingMessageProcessorTest {

    private val now = 1_700_000_000_000L

    private val messageDao = FakeMessageDao()
    private val identityDao = FakeTrustedIdentityDao()

    private val officialKeys = OfficialKeys(
        listOf(OfficialKeys.Entry(displayName = "政府公告", publicKeyBase64 = "OFFICIAL_KEY"))
    )

    private fun processor(floodGuard: FloodGuard = FloodGuard()) = IncomingMessageProcessor(
        messageDao = messageDao,
        trustedIdentityDao = identityDao,
        verifier = fakeVerifier,
        fingerprintOf = { "fp:$it" },
        officialKeys = officialKeys,
        floodGuard = floodGuard,
    )

    private fun frame(
        id: String = "id-1",
        nickname: String = "alice",
        publicKey: String = "KEY_A",
        timestamp: Long = now,
        priority: Int = 0,
        content: String = "hello",
        validSignature: Boolean = true,
    ): ByteArray = testWire(
        id = id,
        nickname = nickname,
        publicKey = publicKey,
        timestamp = timestamp,
        priority = priority,
        content = content,
        validSignature = validSignature,
    ).encode()

    @Test
    fun `valid message is accepted, stored, and marked for relay`() = runTest {
        val result = processor().process(frame(), now)
        val accepted = result as InboundResult.Accepted
        assertTrue(accepted.shouldRelay)
        assertFalse(accepted.message.isOwnMessage)
        assertFalse(accepted.message.trustWarning)
        assertNotNull(messageDao.stored["id-1"])
    }

    @Test
    fun `replayed message id is rejected as duplicate`() = runTest {
        val p = processor()
        p.process(frame(), now)
        assertEquals(InboundResult.Duplicate, p.process(frame(), now))
    }

    @Test
    fun `forged signature is rejected and not stored`() = runTest {
        val result = processor().process(frame(validSignature = false), now)
        assertEquals(InboundResult.Rejected(RejectReason.BAD_SIGNATURE), result)
        assertNull(messageDao.stored["id-1"])
    }

    @Test
    fun `garbage and oversized-field frames are rejected as malformed`() = runTest {
        val p = processor()
        assertEquals(
            InboundResult.Rejected(RejectReason.MALFORMED),
            p.process("not json".toByteArray(), now),
        )
        assertEquals(
            InboundResult.Rejected(RejectReason.MALFORMED),
            p.process(frame(content = "x".repeat(281)), now),
        )
        assertEquals(
            InboundResult.Rejected(RejectReason.MALFORMED),
            p.process(frame(priority = 7), now),
        )
    }

    @Test
    fun `timestamps outside the acceptance window are rejected`() = runTest {
        val p = processor()
        val tooNew = now + IncomingMessageProcessor.MAX_FUTURE_SKEW_MS + 1
        val tooOld = now - IncomingMessageProcessor.MAX_AGE_MS - 1
        assertEquals(
            InboundResult.Rejected(RejectReason.TIMESTAMP_OUT_OF_RANGE),
            p.process(frame(timestamp = tooNew), now),
        )
        assertEquals(
            InboundResult.Rejected(RejectReason.TIMESTAMP_OUT_OF_RANGE),
            p.process(frame(timestamp = tooOld), now),
        )
    }

    @Test
    fun `reserved nickname with non-official key is rejected`() = runTest {
        val result = processor().process(frame(nickname = "政府公告", publicKey = "KEY_A"), now)
        assertEquals(InboundResult.Rejected(RejectReason.OFFICIAL_IMPERSONATION), result)
        assertNull(messageDao.stored["id-1"])
    }

    @Test
    fun `official key gets official flag and skips TOFU`() = runTest {
        val result = processor().process(frame(nickname = "政府公告", publicKey = "OFFICIAL_KEY"), now)
        val accepted = result as InboundResult.Accepted
        assertTrue(accepted.message.isOfficial)
        assertFalse(accepted.message.trustWarning)
        assertTrue(identityDao.identities.isEmpty())
    }

    @Test
    fun `TOFU - first key for a nickname is recorded, second key is flagged`() = runTest {
        val p = processor()
        val first = p.process(frame(id = "id-1", publicKey = "KEY_A"), now) as InboundResult.Accepted
        assertFalse(first.message.trustWarning)
        assertEquals("fp:KEY_A", identityDao.identities["alice"]?.publicKeyFingerprint)

        val second = p.process(frame(id = "id-2", publicKey = "KEY_B"), now) as InboundResult.Accepted
        assertTrue(second.message.trustWarning)
        // First key wins: the stored identity must not be overwritten.
        assertEquals("fp:KEY_A", identityDao.identities["alice"]?.publicKeyFingerprint)
    }

    @Test
    fun `emergency flood from one key is rate limited, official is exempt`() = runTest {
        val guard = FloodGuard(
            emergencyPerKey = PerKeyRateLimiter(maxEvents = 1, windowMs = 60_000L),
        )
        val p = processor(guard)
        val first = p.process(frame(id = "id-1", priority = PRIORITY_EMERGENCY), now)
        assertTrue(first is InboundResult.Accepted)
        assertEquals(
            InboundResult.Rejected(RejectReason.RATE_LIMITED),
            p.process(frame(id = "id-2", priority = PRIORITY_EMERGENCY), now),
        )
        // Normal-priority traffic from the same key is unaffected.
        assertTrue(p.process(frame(id = "id-3"), now) is InboundResult.Accepted)
        // Official emergency messages bypass the per-key limiter.
        val official1 = p.process(
            frame(id = "id-4", nickname = "政府公告", publicKey = "OFFICIAL_KEY", priority = PRIORITY_EMERGENCY),
            now,
        )
        val official2 = p.process(
            frame(id = "id-5", nickname = "政府公告", publicKey = "OFFICIAL_KEY", priority = PRIORITY_EMERGENCY),
            now,
        )
        assertTrue(official1 is InboundResult.Accepted)
        assertTrue(official2 is InboundResult.Accepted)
    }

    @Test
    fun `normal-priority flood from one key is rate limited (R8)`() = runTest {
        val guard = FloodGuard(normalPerKey = PerKeyRateLimiter(maxEvents = 2, windowMs = 60_000L))
        val p = processor(guard)
        assertTrue(p.process(frame(id = "n-1"), now) is InboundResult.Accepted)
        assertTrue(p.process(frame(id = "n-2"), now) is InboundResult.Accepted)
        assertEquals(
            InboundResult.Rejected(RejectReason.RATE_LIMITED),
            p.process(frame(id = "n-3"), now),
        )
    }

    @Test
    fun `Sybil flood with fresh keys is capped by the global bucket (R8 R9)`() = runTest {
        // Per-key never trips (each key sends once), but the global bucket
        // caps the aggregate — the Sybil defense.
        val guard = FloodGuard(
            normalPerKey = PerKeyRateLimiter(maxEvents = 100, windowMs = 60_000L),
            normalGlobal = TokenBucketRateLimiter(capacity = 2.0, refillPerSecond = 0.0),
        )
        val p = processor(guard)
        assertTrue(p.process(frame(id = "s-1", publicKey = "K1"), now) is InboundResult.Accepted)
        assertTrue(p.process(frame(id = "s-2", publicKey = "K2"), now) is InboundResult.Accepted)
        assertEquals(
            InboundResult.Rejected(RejectReason.RATE_LIMITED),
            p.process(frame(id = "s-3", publicKey = "K3"), now),
        )
    }

    @Test
    fun `normal-priority flood does not starve emergency traffic`() = runTest {
        // Global bucket fully drained by normal flood; emergency still admitted
        // because it does not consume the normal global bucket.
        val guard = FloodGuard(
            normalGlobal = TokenBucketRateLimiter(capacity = 1.0, refillPerSecond = 0.0),
        )
        val p = processor(guard)
        assertTrue(p.process(frame(id = "n-1"), now) is InboundResult.Accepted)
        assertEquals(
            InboundResult.Rejected(RejectReason.RATE_LIMITED),
            p.process(frame(id = "n-2"), now),
        )
        assertTrue(p.process(frame(id = "e-1", priority = PRIORITY_EMERGENCY), now) is InboundResult.Accepted)
    }
}
