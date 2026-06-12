package com.broadcast.app.security

import android.app.ActivityManager
import android.content.Context

/**
 * Panic wipe (SECURITY_RISKS R4): one action that erases everything sensitive
 * before a device can be seized and inspected.
 *
 * The primary path is [ActivityManager.clearApplicationUserData], which deletes
 * the entire app data directory — the encrypted database, the database
 * passphrase, channel keys, the signing keyset, all preferences and caches —
 * and then kills the process. After this the wrapped keysets are gone, so even
 * the leftover Keystore master keys can decrypt nothing.
 *
 * This is deliberately heavier than logging out: there is no confirmation step
 * inside this call (the UI must confirm first) and no recovery afterwards.
 */
object SecureWipe {

    /**
     * Wipes all app data and terminates the process. Returns false only if the
     * platform refused (rare); callers should then fall back to manual clears.
     */
    fun panicWipe(context: Context): Boolean {
        val am = context.applicationContext
            .getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.clearApplicationUserData()
    }
}
