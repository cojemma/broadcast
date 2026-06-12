package com.broadcast.app.crypto

/**
 * Per-channel encryption as seen by the message pipeline. Production binding
 * is [ChannelCrypto] (Android keystore-backed storage); tests use fakes.
 */
interface ChannelCipher {

    fun hasKey(channelId: String): Boolean

    /** Null when this device has no key for [channelId]. */
    fun encrypt(channelId: String, plaintext: String): String?

    /** Null when there is no key, the key is wrong, or the payload is tampered. */
    fun decrypt(channelId: String, ciphertextBase64: String): String?

    object None : ChannelCipher {
        override fun hasKey(channelId: String): Boolean = false
        override fun encrypt(channelId: String, plaintext: String): String? = null
        override fun decrypt(channelId: String, ciphertextBase64: String): String? = null
    }
}
