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
 */
class KeyManager(context: Context) {

    private val keysetHandle: KeysetHandle = run {
        SignatureConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, PREFS_FILE)
            .withKeyTemplate(Ed25519PrivateKeyManager.ed25519Template())
            .withMasterKeyUri("$MASTER_KEY_URI_PREFIX$MASTER_KEY_ALIAS")
            .build()
            .keysetHandle
    }

    private val signer: PublicKeySign by lazy {
        keysetHandle.getPrimitive(PublicKeySign::class.java)
    }

    private val publicKeysetBytes: ByteArray by lazy {
        TinkProtoKeysetFormat.serializeKeysetWithoutSecret(keysetHandle.publicKeysetHandle)
    }

    /** Signs [message] with this device's private key. */
    fun sign(message: ByteArray): ByteArray = signer.sign(message)

    /** Verifies [signature] over [message] using the sender's serialized public keyset. */
    fun verify(publicKeyBase64: String, message: ByteArray, signature: ByteArray): Boolean =
        try {
            val verifier = verifierFor(publicKeyBase64)
            verifier.verify(signature, message)
            true
        } catch (e: Exception) {
            false
        }

    /** This device's serialized public keyset, base64-encoded — sent with every message. */
    fun publicKeyBase64(): String = Base64.encodeToString(publicKeysetBytes, Base64.NO_WRAP)

    /** Short fingerprint of this device's public key, shown in Settings for manual verification. */
    fun fingerprint(): String = fingerprintOf(publicKeysetBytes)

    /** Short fingerprint of a remote device's public key, for TOFU comparisons. */
    fun fingerprintOf(publicKeyBase64: String): String =
        fingerprintOf(Base64.decode(publicKeyBase64, Base64.NO_WRAP))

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
