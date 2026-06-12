package com.broadcast.app.mesh

import com.broadcast.app.crypto.ChannelCipher
import com.broadcast.app.crypto.OfficialKeys
import com.broadcast.app.crypto.SignatureVerifier
import com.broadcast.app.data.local.MessageDao
import com.broadcast.app.data.local.MessageEntity
import com.broadcast.app.data.local.PRIORITY_EMERGENCY
import com.broadcast.app.data.local.TrustedIdentityDao
import com.broadcast.app.data.local.TrustedIdentityEntity
import com.broadcast.app.util.PerKeyRateLimiter
import java.util.Base64

sealed interface InboundResult {
    /** Message verified and stored. [shouldRelay] tells the mesh layer to forward it. */
    data class Accepted(val message: MessageEntity, val shouldRelay: Boolean) : InboundResult

    /** Already seen (replay or normal flood echo). Never relay duplicates. */
    data object Duplicate : InboundResult

    data class Rejected(val reason: RejectReason) : InboundResult
}

enum class RejectReason {
    MALFORMED,
    TIMESTAMP_OUT_OF_RANGE,
    BAD_SIGNATURE,
    OFFICIAL_IMPERSONATION,
    EMERGENCY_RATE_LIMITED,
}

/**
 * Single entry point for every frame received from the mesh. Nothing reaches
 * the database or the relay queue without passing this pipeline, in order:
 *
 *  1. decode + structural bounds (cheap, no crypto)
 *  2. timestamp acceptance window (bounds replay of old-but-valid messages)
 *  3. duplicate check by message id (replay + flood-echo suppression)
 *  4. Ed25519 signature verification over the canonical payload
 *  5. official-source resolution; reserved-nickname impersonation is rejected
 *  6. per-key emergency rate limit (only after the key is authenticated,
 *     so an attacker cannot spend a victim's quota by spoofing their key)
 *  7. TOFU identity tracking → trustWarning flag (official keys skip TOFU;
 *     they are verified by key, not nickname)
 *  8. insert; a lost insert race is reported as Duplicate
 */
class IncomingMessageProcessor(
    private val messageDao: MessageDao,
    private val trustedIdentityDao: TrustedIdentityDao,
    private val verifier: SignatureVerifier,
    private val fingerprintOf: (publicKeyBase64: String) -> String,
    private val officialKeys: OfficialKeys,
    private val emergencyLimiter: PerKeyRateLimiter = PerKeyRateLimiter(),
    private val channelCipher: ChannelCipher = ChannelCipher.None,
) {

    suspend fun process(frame: ByteArray, now: Long = System.currentTimeMillis()): InboundResult {
        val wire = WireMessage.decode(frame) ?: return InboundResult.Rejected(RejectReason.MALFORMED)
        return process(wire, now)
    }

    suspend fun process(wire: WireMessage, now: Long = System.currentTimeMillis()): InboundResult {
        if (!wire.isStructurallyValid()) return InboundResult.Rejected(RejectReason.MALFORMED)

        if (wire.timestamp > now + MAX_FUTURE_SKEW_MS || wire.timestamp < now - MAX_AGE_MS) {
            return InboundResult.Rejected(RejectReason.TIMESTAMP_OUT_OF_RANGE)
        }

        if (messageDao.exists(wire.id)) return InboundResult.Duplicate

        val signatureBytes = try {
            Base64.getDecoder().decode(wire.signature)
        } catch (e: IllegalArgumentException) {
            return InboundResult.Rejected(RejectReason.MALFORMED)
        }
        if (!verifier.verify(wire.publicKey, wire.signingPayload(), signatureBytes)) {
            return InboundResult.Rejected(RejectReason.BAD_SIGNATURE)
        }

        val isOfficial = officialKeys.isOfficialKey(wire.publicKey)
        if (!isOfficial && officialKeys.isReservedNickname(wire.nickname)) {
            return InboundResult.Rejected(RejectReason.OFFICIAL_IMPERSONATION)
        }

        if (wire.priority == PRIORITY_EMERGENCY && !isOfficial &&
            !emergencyLimiter.tryAcquire(wire.publicKey, now)
        ) {
            return InboundResult.Rejected(RejectReason.EMERGENCY_RATE_LIMITED)
        }

        val trustWarning = if (isOfficial) false else checkTofu(wire, now)

        // Private-channel messages: best-effort decrypt for display. Without
        // the key the content is stored blank (UI shows "🔒 已加密"); the
        // message still relays — MeshEngine forwards the original wire frame,
        // so relaying never requires decryption.
        val displayContent = if (wire.isEncrypted) {
            channelCipher.decrypt(wire.channelId, wire.content).orEmpty()
        } else {
            wire.content.trim()
        }

        val entity = MessageEntity(
            id = wire.id,
            channelId = wire.channelId,
            senderNickname = wire.nickname,
            senderPublicKey = wire.publicKey,
            content = displayContent,
            isEncrypted = wire.isEncrypted,
            timestamp = wire.timestamp,
            receivedAt = now,
            isOwnMessage = false,
            priority = wire.priority,
            trustWarning = trustWarning,
            signature = wire.signature,
            isOfficial = isOfficial,
        )
        if (messageDao.insert(entity) == -1L) return InboundResult.Duplicate

        return InboundResult.Accepted(entity, shouldRelay = true)
    }

    /**
     * Trust-on-first-use: the first key seen for a nickname is recorded; a
     * later message using the same nickname with a different key is flagged
     * (the stored identity is NOT overwritten — first key wins).
     */
    private suspend fun checkTofu(wire: WireMessage, now: Long): Boolean {
        val fingerprint = fingerprintOf(wire.publicKey)
        val known = trustedIdentityDao.getByNickname(wire.nickname)
        return when {
            known == null -> {
                trustedIdentityDao.upsert(
                    TrustedIdentityEntity(
                        nickname = wire.nickname,
                        publicKeyFingerprint = fingerprint,
                        firstSeenAt = now,
                    )
                )
                false
            }
            known.publicKeyFingerprint == fingerprint -> false
            else -> true
        }
    }

    companion object {
        /** Tolerated clock skew for messages dated in the future. */
        const val MAX_FUTURE_SKEW_MS = 10L * 60 * 1000

        /**
         * Oldest accepted message age. Matches the retention window: anything
         * older would be deleted immediately, but its id would vanish from the
         * dedup table, allowing endless re-flooding of the same signed message.
         */
        const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    }
}
