package com.broadcast.app.crypto

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/**
 * Canonical byte encoding of the fields covered by a message signature.
 *
 * Every field is length-prefixed (4-byte big-endian) so that no two distinct
 * field tuples can produce the same byte stream (e.g. ("ab","c") vs ("a","bc")).
 * The encoding starts with a domain-separation tag so signatures made here can
 * never be confused with signatures over other payload kinds (flags, key
 * rotation announcements, ...) added later — those must use a different tag.
 *
 * The signature covers the sender's public key, so a valid signature cannot be
 * re-attached to a different key, and covers channel/timestamp/priority, so a
 * signed message cannot be replayed into another channel, time, or priority.
 *
 * TTL is deliberately NOT covered: it is decremented at every relay hop, so it
 * cannot be bound by the origin signature. Everything else, including the
 * isEncrypted flag, is signed (flipping it would make recipients render
 * ciphertext as plaintext or vice versa).
 */
object SigningPayload {

    private const val DOMAIN = "broadcast.msg.v1"

    fun of(
        id: String,
        channelId: String,
        senderNickname: String,
        senderPublicKey: String,
        timestamp: Long,
        priority: Int,
        isEncrypted: Boolean,
        content: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val data = DataOutputStream(out)
        data.writeLengthPrefixed(DOMAIN)
        data.writeLengthPrefixed(id)
        data.writeLengthPrefixed(channelId)
        data.writeLengthPrefixed(senderNickname)
        data.writeLengthPrefixed(senderPublicKey)
        data.writeLong(timestamp)
        data.writeInt(priority)
        data.writeBoolean(isEncrypted)
        data.writeLengthPrefixed(content)
        data.flush()
        return out.toByteArray()
    }

    private fun DataOutputStream.writeLengthPrefixed(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }
}
