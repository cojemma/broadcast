package com.broadcast.app.mesh

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Wraps the Nearby Connections SDK (Strategy.P2P_CLUSTER): advertises and
 * discovers simultaneously, auto-accepts connections, and exposes the
 * connected-endpoint set as a [MeshTransport].
 *
 * Privacy: the advertised endpoint name is a random per-session token, NOT the
 * user's nickname — the radio layer must not leak a stable identity to anyone
 * scanning without even connecting. (The fixed SERVICE_ID still fingerprints
 * "a device running this app"; accepted limitation, see NEXT_STEPS.)
 */
class NearbyMeshManager(
    context: Context,
    private val onFrame: (frame: ByteArray, fromEndpointId: String) -> Unit,
) : MeshTransport {

    private val client = Nearby.getConnectionsClient(context.applicationContext)
    private val sessionToken = UUID.randomUUID().toString().take(8)
    private val connectedEndpoints = ConcurrentHashMap.newKeySet<String>()

    private val _peerCount = MutableStateFlow(0)
    val peerCount: StateFlow<Int> = _peerCount

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return // frames are BYTES-only
            val bytes = payload.asBytes() ?: return
            onFrame(bytes, endpointId)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Open mesh: accept everyone. Authenticity lives in per-message
            // signatures, not in the link layer.
            client.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                connectedEndpoints.add(endpointId)
                _peerCount.value = connectedEndpoints.size
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpoints.remove(endpointId)
            _peerCount.value = connectedEndpoints.size
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            client.requestConnection(sessionToken, endpointId, connectionCallback)
                .addOnFailureListener { /* both sides race to connect; one side losing is normal */ }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    fun start() {
        client.startAdvertising(
            sessionToken,
            SERVICE_ID,
            connectionCallback,
            AdvertisingOptions.Builder().setStrategy(STRATEGY).build(),
        )
        client.startDiscovery(
            SERVICE_ID,
            discoveryCallback,
            DiscoveryOptions.Builder().setStrategy(STRATEGY).build(),
        )
    }

    fun stop() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        connectedEndpoints.clear()
        _peerCount.value = 0
    }

    override fun broadcastFrame(frame: ByteArray, excludeEndpointId: String?) {
        val targets = connectedEndpoints.filter { it != excludeEndpointId }
        if (targets.isEmpty()) return
        client.sendPayload(targets, Payload.fromBytes(frame))
    }

    private companion object {
        const val SERVICE_ID = "com.broadcast.app"
        val STRATEGY: Strategy = Strategy.P2P_CLUSTER
    }
}
