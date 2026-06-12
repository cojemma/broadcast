package com.broadcast.app.crypto

/**
 * Verifies a detached signature over a message using a serialized public
 * keyset. Production binding is [KeyManager.verify]; tests substitute fakes.
 */
fun interface SignatureVerifier {
    fun verify(publicKeyBase64: String, message: ByteArray, signature: ByteArray): Boolean
}
