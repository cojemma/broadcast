package com.broadcast.app.mesh

import com.broadcast.app.crypto.OfficialKeys
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshEngineTest {

    private val now = 1_700_000_000_000L

    private val messageDao = FakeMessageDao()
    private val transport = RecordingTransport()
    private val seenCache = SeenMessageCache()

    private val engine = MeshEngine(
        processor = IncomingMessageProcessor(
            messageDao = messageDao,
            trustedIdentityDao = FakeTrustedIdentityDao(),
            verifier = fakeVerifier,
            fingerprintOf = { "fp:$it" },
            officialKeys = OfficialKeys(emptyList()),
        ),
        seenCache = seenCache,
        transport = transport,
    )

    @Test
    fun `accepted message is relayed with decremented ttl, excluding source`() = runTest {
        val wire = testWire(ttl = 5, timestamp = now)
        val result = engine.handleIncomingFrame(wire.encode(), fromEndpointId = "ep-1", now = now)

        assertTrue(result is InboundResult.Accepted)
        assertEquals(1, transport.broadcasts.size)
        val relayed = WireMessage.decode(transport.broadcasts[0].frame)!!
        assertEquals(4, relayed.ttl)
        assertEquals(wire.id, relayed.id)
        assertEquals(wire.signature, relayed.signature)
        assertEquals("ep-1", transport.broadcasts[0].excludeEndpointId)
    }

    @Test
    fun `ttl 1 message is accepted and displayed but not relayed`() = runTest {
        val result = engine.handleIncomingFrame(
            testWire(ttl = 1, timestamp = now).encode(), "ep-1", now,
        )
        assertTrue(result is InboundResult.Accepted)
        assertTrue(transport.broadcasts.isEmpty())
    }

    @Test
    fun `messages older than one hour still display but are not relayed`() = runTest {
        val old = now - MeshEngine.MAX_RELAY_AGE_MS - 1
        val result = engine.handleIncomingFrame(
            testWire(ttl = 5, timestamp = old).encode(), "ep-1", now,
        )
        assertTrue(result is InboundResult.Accepted)
        assertTrue(transport.broadcasts.isEmpty())
    }

    @Test
    fun `flood echo is dropped by seen cache without re-relay`() = runTest {
        val frame = testWire(ttl = 5, timestamp = now).encode()
        engine.handleIncomingFrame(frame, "ep-1", now)
        val echo = engine.handleIncomingFrame(frame, "ep-2", now)

        assertEquals(InboundResult.Duplicate, echo)
        assertEquals(1, transport.broadcasts.size)
    }

    @Test
    fun `rejected frame does not poison the seen cache`() = runTest {
        val forged = testWire(ttl = 5, timestamp = now, validSignature = false)
        val rejected = engine.handleIncomingFrame(forged.encode(), "ep-1", now)
        assertEquals(InboundResult.Rejected(RejectReason.BAD_SIGNATURE), rejected)
        assertNull(messageDao.stored[forged.id])

        // The legitimate message with the same id must still get through.
        val genuine = testWire(ttl = 5, timestamp = now, validSignature = true)
        val accepted = engine.handleIncomingFrame(genuine.encode(), "ep-2", now)
        assertTrue(accepted is InboundResult.Accepted)
    }

    @Test
    fun `originated message is broadcast to all and marked seen`() = runTest {
        val wire = testWire(ttl = 5, timestamp = now)
        engine.originateMessage(wire, now)

        assertEquals(1, transport.broadcasts.size)
        assertNull(transport.broadcasts[0].excludeEndpointId)

        // A neighbor echoing our own message back must be dropped, not re-relayed.
        val echo = engine.handleIncomingFrame(wire.encode(), "ep-1", now)
        assertEquals(InboundResult.Duplicate, echo)
        assertEquals(1, transport.broadcasts.size)
    }
}
