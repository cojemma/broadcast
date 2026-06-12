package com.broadcast.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.broadcast.app.BroadcastApplication
import com.broadcast.app.mesh.MeshEngine
import com.broadcast.app.mesh.NearbyMeshManager
import com.broadcast.app.mesh.SeenMessageCache
import com.broadcast.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Owns the lifecycle of the mesh stack (Plan.md: NearbyMeshManager + MeshEngine
 * + SeenMessageCache) and keeps it alive in the background behind a persistent
 * connectedDevice-type foreground notification.
 */
class MeshForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var transport: NearbyMeshManager? = null
    private var engine: MeshEngine? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val app = application as BroadcastApplication

        val seenCache = SeenMessageCache()
        val transport = NearbyMeshManager(this) { frame, fromEndpointId ->
            scope.launch { engine?.handleIncomingFrame(frame, fromEndpointId) }
        }
        val engine = MeshEngine(
            processor = app.incomingMessageProcessor,
            seenCache = seenCache,
            transport = transport,
        )
        this.transport = transport
        this.engine = engine

        MeshSessionState.onServiceStarted(engine)
        scope.launch {
            transport.peerCount.collect { count ->
                MeshSessionState.updatePeerCount(count)
                notificationManager.notify(NOTIFICATION_ID, buildNotification(count))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(peerCount = 0),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                0
            },
        )
        transport?.start()
        return START_STICKY
    }

    override fun onDestroy() {
        transport?.stop()
        MeshSessionState.onServiceStopped()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(peerCount: Int): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Broadcast mesh 運作中")
            .setContentText("已連線 $peerCount 台裝置")
            .setOngoing(true)
            .setContentIntent(contentIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Mesh 連線狀態",
                NotificationManager.IMPORTANCE_LOW,
            )
        )
    }

    private val notificationManager: NotificationManager
        get() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val CHANNEL_ID = "mesh_service"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) {
            context.startForegroundService(Intent(context, MeshForegroundService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MeshForegroundService::class.java))
        }
    }
}
