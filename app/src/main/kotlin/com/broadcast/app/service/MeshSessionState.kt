package com.broadcast.app.service

import com.broadcast.app.mesh.MeshEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Process-wide bridge between the foreground service (which owns the mesh
 * stack's lifecycle) and the UI/repository layers. No Binder/AIDL needed —
 * everything lives in one process.
 */
object MeshSessionState {

    private val _connectedPeerCount = MutableStateFlow(0)
    val connectedPeerCount: StateFlow<Int> = _connectedPeerCount

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning

    /** Set by MeshForegroundService while running; null when the mesh is down. */
    @Volatile
    var meshEngine: MeshEngine? = null
        private set

    fun onServiceStarted(engine: MeshEngine) {
        meshEngine = engine
        _isServiceRunning.value = true
    }

    fun onServiceStopped() {
        meshEngine = null
        _isServiceRunning.value = false
        _connectedPeerCount.value = 0
    }

    fun updatePeerCount(count: Int) {
        _connectedPeerCount.value = count
    }
}
