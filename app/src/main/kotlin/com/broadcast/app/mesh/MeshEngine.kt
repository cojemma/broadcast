package com.broadcast.app.mesh

/**
 * Mesh flooding logic (Plan.md Phase 3): dedup via [SeenMessageCache],
 * verification via [IncomingMessageProcessor], TTL-decremented relay to all
 * neighbors except the source.
 *
 * Order of operations on an inbound frame:
 *  1. decode (drop malformed before touching any state)
 *  2. seen-cache check — a flood echo is dropped without re-verification
 *  3. full verification pipeline (signature, replay, official, TOFU, ...)
 *  4. mark seen ONLY for verified-or-stored ids: marking unverified ids would
 *     let an attacker pre-poison the cache with a forged frame whose id
 *     matches a legitimate message and suppress the real one
 *  5. relay with ttl-1 when ttl > 1 and the message is younger than
 *     [MAX_RELAY_AGE_MS] (older messages still display, but stop spreading)
 */
class MeshEngine(
    private val processor: IncomingMessageProcessor,
    private val seenCache: SeenMessageCache,
    private val transport: MeshTransport,
) {

    suspend fun handleIncomingFrame(
        frame: ByteArray,
        fromEndpointId: String,
        now: Long = System.currentTimeMillis(),
    ): InboundResult {
        val wire = WireMessage.decode(frame) ?: return InboundResult.Rejected(RejectReason.MALFORMED)

        if (seenCache.hasSeen(wire.id, now)) return InboundResult.Duplicate

        val result = processor.process(wire, now)
        when (result) {
            is InboundResult.Accepted -> {
                seenCache.markSeen(wire.id, now)
                if (result.shouldRelay) maybeRelay(wire, fromEndpointId, now)
            }
            InboundResult.Duplicate -> seenCache.markSeen(wire.id, now)
            is InboundResult.Rejected -> Unit // never cache rejected ids
        }
        return result
    }

    /**
     * Injects a locally-originated, already-signed message into the mesh.
     * The caller (repository) has already validated and persisted it.
     */
    fun originateMessage(wire: WireMessage, now: Long = System.currentTimeMillis()) {
        seenCache.markSeen(wire.id, now)
        transport.broadcastFrame(wire.encode(), excludeEndpointId = null)
    }

    private fun maybeRelay(wire: WireMessage, fromEndpointId: String, now: Long) {
        if (now - wire.timestamp > MAX_RELAY_AGE_MS) return
        if (wire.ttl <= 1) return
        transport.broadcastFrame(
            wire.copy(ttl = wire.ttl - 1).encode(),
            excludeEndpointId = fromEndpointId,
        )
    }

    companion object {
        /** Messages older than this still display but are no longer relayed. */
        const val MAX_RELAY_AGE_MS = 60L * 60 * 1000
    }
}
