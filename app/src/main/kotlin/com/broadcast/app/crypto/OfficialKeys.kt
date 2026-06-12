package com.broadcast.app.crypto

/**
 * Pre-provisioned public keys for official broadcast sources (NEXT_STEPS #4).
 *
 * Official senders are identified by their exact public keyset, never by
 * nickname, so an adversary cannot squat an official name via TOFU. Nicknames
 * listed here are additionally *reserved*: an inbound message claiming a
 * reserved nickname with a non-official key is rejected outright (not just
 * flagged), and local users are prevented from picking a reserved nickname.
 */
class OfficialKeys(entries: List<Entry>) {

    data class Entry(
        /** Display name shown for this source, e.g. "政府公告". Reserved. */
        val displayName: String,
        /** Serialized Ed25519 public keyset, base64 (same format KeyManager emits). */
        val publicKeyBase64: String,
    )

    private val byKey: Map<String, Entry> = entries.associateBy { it.publicKeyBase64 }
    private val reservedNicknames: Set<String> = entries.map { normalize(it.displayName) }.toSet()

    fun isOfficialKey(publicKeyBase64: String): Boolean = byKey.containsKey(publicKeyBase64)

    /** True if [nickname] is reserved for an official source. */
    fun isReservedNickname(nickname: String): Boolean = normalize(nickname) in reservedNicknames

    /**
     * True if a message with this nickname/key pair impersonates an official
     * source: the nickname is reserved but the key is not an official key.
     */
    fun isImpersonation(nickname: String, publicKeyBase64: String): Boolean =
        isReservedNickname(nickname) && !isOfficialKey(publicKeyBase64)

    private fun normalize(nickname: String): String = nickname.trim().lowercase()

    companion object {
        /**
         * Keys bundled with this build. Populate before any real deployment;
         * ship multiple keys per source to allow rollover of a compromised key
         * (retire by removing it in an app update).
         */
        val BUNDLED = OfficialKeys(emptyList())
    }
}
