package com.broadcast.app.data.local

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.security.SecureRandom

/**
 * Supplies the SQLCipher passphrase for the encrypted Room database
 * (SECURITY_RISKS R4: device-seizure defense).
 *
 * A random 32-byte passphrase is generated once, wrapped by a Tink AEAD keyset
 * that is itself protected by an Android Keystore master key, and stored in
 * SharedPreferences. The plaintext passphrase therefore never touches disk —
 * an attacker who pulls the prefs file off a seized device cannot unwrap it
 * without the Keystore key, which is non-exportable and (on supported
 * hardware) backed by the secure element / TEE.
 */
class DatabaseKeyProvider(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    private val aead: Aead = run {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(appContext, KEYSET_NAME, KEYSET_PREFS_FILE)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("$MASTER_KEY_URI_PREFIX$MASTER_KEY_ALIAS")
            .build()
            .keysetHandle
            .getPrimitive(Aead::class.java)
    }

    /** Returns the database passphrase, generating and persisting it on first use. */
    fun getOrCreatePassphrase(): ByteArray {
        prefs.getString(PASSPHRASE_KEY, null)?.let { stored ->
            runCatching { aead.decrypt(Base64.decode(stored, Base64.NO_WRAP), AAD) }
                .getOrNull()
                ?.let { return it }
            // Unwrap failed (corrupt/rotated keyset): fall through and regenerate.
            // The old encrypted DB becomes unreadable, which is acceptable —
            // seizure safety beats recovering unreadable data.
        }
        val passphrase = ByteArray(PASSPHRASE_BYTES).also { SecureRandom().nextBytes(it) }
        val wrapped = aead.encrypt(passphrase, AAD)
        prefs.edit().putString(PASSPHRASE_KEY, Base64.encodeToString(wrapped, Base64.NO_WRAP)).apply()
        return passphrase
    }

    /** Destroys the passphrase so the encrypted database can never be reopened. */
    fun wipePassphrase() {
        prefs.edit().remove(PASSPHRASE_KEY).apply()
    }

    private companion object {
        const val PREFS_FILE = "broadcast_db_key_prefs"
        const val KEYSET_PREFS_FILE = "broadcast_db_keyset_prefs"
        const val KEYSET_NAME = "db_master_keyset"
        const val MASTER_KEY_ALIAS = "broadcast_db_master_key"
        const val MASTER_KEY_URI_PREFIX = "android-keystore://"
        const val PASSPHRASE_KEY = "db_passphrase"
        const val PASSPHRASE_BYTES = 32
        val AAD = "broadcast.db.v1".toByteArray(Charsets.UTF_8)
    }
}
