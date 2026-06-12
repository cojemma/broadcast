package com.broadcast.app.mesh

import com.broadcast.app.crypto.SigningPayload
import com.broadcast.app.util.MAX_MESSAGE_LENGTH
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The over-the-air representation of one broadcast message. This is exactly
 * what gets handed to the mesh transport and what arrives from peers — nothing
 * in here is trusted until [com.broadcast.app.mesh.IncomingMessageProcessor]
 * has verified it.
 */
@Serializable
data class WireMessage(
    val v: Int = WIRE_VERSION,
    val id: String,
    val channelId: String,
    val nickname: String,
    /** Sender's serialized public keyset, base64. */
    val publicKey: String,
    val timestamp: Long,
    val priority: Int,
    /** Private-channel ciphertext flag. Signed — see [SigningPayload]. */
    val isEncrypted: Boolean = false,
    /** Remaining relay hops. Decremented per hop, hence NOT signed. */
    val ttl: Int = DEFAULT_TTL,
    val content: String,
    /** Ed25519 signature over [signingPayload], base64. */
    val signature: String,
) {

    /** The canonical bytes this message's signature must verify against. */
    fun signingPayload(): ByteArray = SigningPayload.of(
        id = id,
        channelId = channelId,
        senderNickname = nickname,
        senderPublicKey = publicKey,
        timestamp = timestamp,
        priority = priority,
        isEncrypted = isEncrypted,
        content = content,
    )

    /**
     * Structural sanity checks on completely untrusted input. Cheap; runs
     * before any crypto. Bounds protect parsers and the database from
     * oversized adversarial fields.
     */
    fun isStructurallyValid(): Boolean =
        v == WIRE_VERSION &&
            id.isNotEmpty() && id.length <= MAX_ID_LENGTH &&
            channelId.isNotEmpty() && channelId.length <= MAX_CHANNEL_ID_LENGTH &&
            nickname.isNotBlank() && nickname.length <= MAX_NICKNAME_LENGTH &&
            publicKey.isNotEmpty() && publicKey.length <= MAX_KEY_LENGTH &&
            signature.isNotEmpty() && signature.length <= MAX_SIGNATURE_LENGTH &&
            priority in MIN_PRIORITY..MAX_PRIORITY &&
            ttl in 1..MAX_TTL &&
            content.isNotBlank() &&
            // Ciphertext is base64(IV || AES-GCM output) of a ≤280-char
            // plaintext, so it gets a proportionally larger cap.
            content.length <= (if (isEncrypted) MAX_ENCRYPTED_CONTENT_LENGTH else MAX_MESSAGE_LENGTH)

    fun encode(): ByteArray = json.encodeToString(serializer(), this).toByteArray(Charsets.UTF_8)

    companion object {
        const val WIRE_VERSION = 1

        const val MAX_ID_LENGTH = 64
        const val MAX_CHANNEL_ID_LENGTH = 64
        const val MAX_NICKNAME_LENGTH = 32
        const val MAX_KEY_LENGTH = 512
        const val MAX_SIGNATURE_LENGTH = 256

        /** Hard cap on a raw inbound frame, rejected before JSON parsing. */
        const val MAX_WIRE_BYTES = 4 * 1024

        const val MIN_PRIORITY = 0
        const val MAX_PRIORITY = 1

        const val DEFAULT_TTL = 5
        const val MAX_TTL = 10

        /** base64((12-byte IV) + (≤280 chars UTF-8 ≤ 840 bytes) + 16-byte tag) ≈ 1158. */
        const val MAX_ENCRYPTED_CONTENT_LENGTH = 1200

        // ignoreUnknownKeys lets older builds read frames from newer builds
        // that append fields without bumping WIRE_VERSION.
        private val json = Json { ignoreUnknownKeys = true }

        /** Decodes an untrusted frame; null on any parse failure or oversize. */
        fun decode(bytes: ByteArray): WireMessage? {
            if (bytes.isEmpty() || bytes.size > MAX_WIRE_BYTES) return null
            return try {
                json.decodeFromString(serializer(), bytes.toString(Charsets.UTF_8))
            } catch (e: SerializationException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }
    }
}
