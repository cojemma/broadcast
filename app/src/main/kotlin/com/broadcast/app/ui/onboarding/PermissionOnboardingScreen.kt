package com.broadcast.app.ui.onboarding

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.broadcast.app.permissions.RequiredPermissions

private data class PermissionCard(val title: String, val rationale: String)

private fun permissionCards(): List<PermissionCard> = buildList {
    add(
        PermissionCard(
            title = "藍牙",
            rationale = "用來發現附近的裝置並建立 mesh 連線。訊息只在裝置之間直接傳遞,不經過任何伺服器。",
        )
    )
    add(
        PermissionCard(
            title = "定位",
            rationale = "Android 規定:掃描附近裝置(BLE/Wi-Fi)必須授予定位權限。本 app 不會記錄或傳送你的位置。",
        )
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(
            PermissionCard(
                title = "附近的 Wi-Fi 裝置",
                rationale = "讓裝置間可用 Wi-Fi Direct 高速傳輸,擴大 mesh 範圍與速度。",
            )
        )
        add(
            PermissionCard(
                title = "通知",
                rationale = "背景 mesh 服務需要常駐通知,讓你知道轉發功能正在運作。",
            )
        )
    }
}

/**
 * Full onboarding (Plan.md Phase 5): explains why each permission is needed
 * before requesting, then hands off to the app once everything is granted.
 */
@Composable
fun PermissionOnboardingScreen(onAllGranted: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (RequiredPermissions.allGranted(context)) onAllGranted()
    }

    Scaffold { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text("開始之前", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Broadcast 在沒有網路時,透過藍牙與 Wi-Fi 在裝置之間接力傳遞訊息。需要以下權限才能運作:",
                modifier = Modifier.padding(top = 8.dp),
            )

            LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                items(permissionCards()) { card ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(card.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                card.rationale,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { launcher.launch(RequiredPermissions.forThisDevice().toTypedArray()) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 56.dp),
            ) {
                Text("開始使用", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
