package com.broadcast.app.crypto

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager

/**
 * Android binding of [ChannelCipher] (Plan.md #11). Derived channel keys are
 * never stored in Room or in plaintext prefs: each key is wrapped by a Tink
 * AEAD keyset that is itself protected by an Android Keystore master key, then
 * kept in SharedPreferences keyed by channelId.
 */
class ChannelCrypto(context: Context) : ChannelCipher {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    private val aead: Aead = run {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context.applicationContext, KEYSET_NAME, KEYSET_PREFS_FILE)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("$MASTER_KEY_URI_PREFIX$MASTER_KEY_ALIAS")
            .build()
            .keysetHandle
            .getPrimitive(Aead::class.java)
    }

    /**
     * Derives the channel id + key from name/password, stores the wrapped key,
     * and returns the channelId. Same name+password on any device yields the
     * same channel.
     */
    fun joinChannel(channelName: String, password: CharArray): String {
        val channelId = ChannelKeyDerivation.deriveChannelId(channelName)
        val key = ChannelKeyDerivation.deriveKey(channelName, password)
        val wrapped = aead.encrypt(key, channelId.toByteArray(Charsets.UTF_8))
        key.fill(0)
        prefs.edit()
            .putString(channelId, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .apply()
        return channelId
    }

    fun forgetChannel(channelId: String) {
        prefs.edit().remove(channelId).apply()
    }

    /** Removes every stored channel key (panic wipe, SECURITY_RISKS R4). */
    fun wipeAllChannelKeys() {
        prefs.edit().clear().apply()
    }

    override fun hasKey(channelId: String): Boolean = prefs.contains(channelId)

    override fun encrypt(channelId: String, plaintext: String): String? {
        val key = unwrapKey(channelId) ?: return null
        return try {
            ChannelKeyDerivation.encrypt(key, channelId, plaintext)
        } finally {
            key.fill(0)
        }
    }

    override fun decrypt(channelId: String, ciphertextBase64: String): String? {
        val key = unwrapKey(channelId) ?: return null
        return try {
            ChannelKeyDerivation.decrypt(key, channelId, ciphertextBase64)
        } finally {
            key.fill(0)
        }
    }

    private fun unwrapKey(channelId: String): ByteArray? {
        val stored = prefs.getString(channelId, null) ?: return null
        return try {
            aead.decrypt(Base64.decode(stored, Base64.NO_WRAP), channelId.toByteArray(Charsets.UTF_8))
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val PREFS_FILE = "broadcast_channel_keys"
        const val KEYSET_PREFS_FILE = "broadcast_channel_keyset_prefs"
        const val KEYSET_NAME = "channel_master_keyset"
        const val MASTER_KEY_ALIAS = "broadcast_channel_master_key"
        const val MASTER_KEY_URI_PREFIX = "android-keystore://"
    }
}
