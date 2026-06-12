package com.broadcast.app.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure crypto for private channels (Plan.md #11): channel id and symmetric key
 * are both derived from the channel name + password, so any two devices with
 * the same inputs converge on the same channel without ever exchanging key
 * material over the mesh.
 *
 * - channelId = SHA-256(channelName) hex prefix — public, safe to route on,
 *   contains no password information.
 * - key = PBKDF2-HMAC-SHA256(password, salt = domain-tag + channelName,
 *   100k iterations, 256 bit).
 * - Messages: AES-256-GCM, random 96-bit IV per message, wire format
 *   base64(IV || ciphertext+tag). channelId is bound as GCM associated data,
 *   so a ciphertext cannot be replayed into a different channel that happens
 *   to share the same password.
 */
object ChannelKeyDerivation {

    private const val DOMAIN = "broadcast.channel.v1"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val random = SecureRandom()

    fun deriveChannelId(channelName: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$DOMAIN:${channelName.trim()}".toByteArray(Charsets.UTF_8))
        return "ch-" + digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun deriveKey(channelName: String, password: CharArray): ByteArray {
        val salt = "$DOMAIN:salt:${channelName.trim()}".toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun encrypt(key: ByteArray, channelId: String, plaintext: String): String {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(channelId.toByteArray(Charsets.UTF_8))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(iv + ciphertext)
    }

    /** Null when the key is wrong, the payload is tampered, or input is malformed. */
    fun decrypt(key: ByteArray, channelId: String, encoded: String): String? = try {
        val blob = Base64.getDecoder().decode(encoded)
        require(blob.size > IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, blob, 0, IV_BYTES),
        )
        cipher.updateAAD(channelId.toByteArray(Charsets.UTF_8))
        String(cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }
}
