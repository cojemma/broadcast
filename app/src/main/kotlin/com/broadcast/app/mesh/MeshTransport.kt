package com.broadcast.app.mesh

/**
 * Abstraction over the radio layer. Production binding is NearbyMeshManager
 * (Nearby Connections); tests substitute fakes so MeshEngine logic runs on JVM.
 */
fun interface MeshTransport {

    /**
     * Sends [frame] to every currently connected endpoint except
     * [excludeEndpointId] (the neighbor a relayed frame arrived from).
     */
    fun broadcastFrame(frame: ByteArray, excludeEndpointId: String?)
}
