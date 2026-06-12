package com.broadcast.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.broadcast.app.BroadcastApplication
import com.broadcast.app.permissions.RequiredPermissions
import com.broadcast.app.service.MeshForegroundService
import com.broadcast.app.ui.navigation.AppNavHost
import com.broadcast.app.ui.theme.BroadcastTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BroadcastTheme {
                // Permission onboarding is the start destination until granted;
                // it calls back here so the mesh service starts right away.
                AppNavHost(onPermissionsGranted = ::startMeshServiceIfEnabled)
            }
        }

        if (RequiredPermissions.allGranted(this)) {
            startMeshServiceIfEnabled()
        }
    }

    private fun startMeshServiceIfEnabled() {
        lifecycleScope.launch {
            val app = application as BroadcastApplication
            if (app.settingsDataStore.preferences.first().serviceAutoStart) {
                MeshForegroundService.start(this@MainActivity)
            }
        }
    }
}
