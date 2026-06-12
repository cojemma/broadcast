package com.broadcast.app.crypto

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.PublicKeySign
import com.google.crypto.tink.PublicKeyVerify
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.signature.Ed25519PrivateKeyManager
import com.google.crypto.tink.signature.SignatureConfig
import java.security.MessageDigest

/**
 * Owns this device's Ed25519 signing identity. The private keyset is stored
 * locally, wrapped by an Android Keystore master key (AndroidKeysetManager),
 * and never leaves the device. The public keyset is serialized (no secret
 * material) and shared with other devices as the device's "public key".
 *
 * The identity is rotatable ([rotateIdentity]) — a permanent public key on
 * every message is otherwise a stable identifier an in-mesh adversary can use
 * to track a user across locations and count active users (SECURITY_RISKS R2).
 */
class KeyManager(context: Context) {

    private val appContext = context.applicationContext

    // Mutable so rotateIdentity() can swap in a freshly generated identity.
    // Rebuilt together so signer/publicKey never reflect a half-rotated state.
    @Volatile
    private var identity: Identity = loadOrCreateIdentity()

    private class Identity(val handle: KeysetHandle) {
        val signer: PublicKeySign = handle.getPrimitive(PublicKeySign::class.java)
        val publicKeysetBytes: ByteArray =
            TinkProtoKeysetFormat.serializeKeysetWithoutSecret(handle.publicKeysetHandle)
    }

    /** Signs [message] with this device's current private key. */
    fun sign(message: ByteArray): ByteArray = identity.signer.sign(message)

    /** Verifies [signature] over [message] using the sender's serialized public keyset. */
    fun verify(publicKeyBase64: String, message: ByteArray, signature: ByteArray): Boolean =
        try {
            verifierFor(publicKeyBase64).verify(signature, message)
            true
        } catch (e: Exception) {
            false
        }

    /** This device's serialized public keyset, base64-encoded — sent with every message. */
    fun publicKeyBase64(): String = Base64.encodeToString(identity.publicKeysetBytes, Base64.NO_WRAP)

    /** Short fingerprint of this device's public key, shown in Settings for manual verification. */
    fun fingerprint(): String = fingerprintOf(identity.publicKeysetBytes)

    /** Short fingerprint of a remote device's public key, for TOFU comparisons. */
    fun fingerprintOf(publicKeyBase64: String): String =
        fingerprintOf(Base64.decode(publicKeyBase64, Base64.NO_WRAP))

    /**
     * Discards the current identity and generates a fresh keypair. Future
     * messages are signed with the new key and can no longer be linked to past
     * activity by an observer correlating public keys.
     *
     * Caller must warn the user this breaks the TOFU chain: peers who already
     * recorded this nickname under the old key will flag the new key as a
     * possible impersonation (see SettingsViewModel.onResetIdentity).
     */
    @Synchronized
    fun rotateIdentity() {
        // Drop the stored keyset so AndroidKeysetManager generates a new one.
        appContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .edit()
            .remove(KEYSET_NAME)
            .apply()
        identity = createNewIdentity()
    }

    private fun loadOrCreateIdentity(): Identity {
        SignatureConfig.register()
        return Identity(buildKeysetManager().keysetHandle)
    }

    private fun createNewIdentity(): Identity = Identity(buildKeysetManager().keysetHandle)

    private fun buildKeysetManager(): AndroidKeysetManager =
        AndroidKeysetManager.Builder()
            .withSharedPref(appContext, KEYSET_NAME, PREFS_FILE)
            .withKeyTemplate(Ed25519PrivateKeyManager.ed25519Template())
            .withMasterKeyUri("$MASTER_KEY_URI_PREFIX$MASTER_KEY_ALIAS")
            .build()

    private fun fingerprintOf(publicKeysetBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(publicKeysetBytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun verifierFor(publicKeyBase64: String): PublicKeyVerify {
        val bytes = Base64.decode(publicKeyBase64, Base64.NO_WRAP)
        val handle = TinkProtoKeysetFormat.parseKeysetWithoutSecret(bytes)
        return handle.getPrimitive(PublicKeyVerify::class.java)
    }

    private companion object {
        const val PREFS_FILE = "broadcast_keyset_prefs"
        const val KEYSET_NAME = "device_identity_keyset"
        const val MASTER_KEY_ALIAS = "broadcast_master_key"
        const val MASTER_KEY_URI_PREFIX = "android-keystore://"
    }
}
