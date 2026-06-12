package com.broadcast.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.broadcast.app.security.SecureWipe
import com.broadcast.app.ui.ViewModelFactory
import com.broadcast.app.ui.theme.EmergencyRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = ViewModelFactory),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }
    var showWipeDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
        ResetIdentityDialog(
            onConfirm = {
                viewModel.onResetIdentity()
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false },
        )
    }

    if (showWipeDialog) {
        PanicWipeDialog(
            onConfirm = {
                showWipeDialog = false
                SecureWipe.panicWipe(context) // wipes all data and kills the app
            },
            onDismiss = { showWipeDialog = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("設定") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            SettingCard(title = "我的暱稱", description = "其他人會看到這個名字。") {
                OutlinedTextField(
                    value = state.nickname,
                    onValueChange = viewModel::onNicknameChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    singleLine = true,
                )
            }

            SettingCard(
                title = "訊息接力次數:${state.ttl} 次",
                description = "你的訊息最多會經過幾台手機接力傳遞。次數越多傳得越遠,但也越耗電。一般情況用 5 即可。",
            ) {
                Slider(
                    value = state.ttl.toFloat(),
                    onValueChange = { viewModel.onTtlChange(it.toInt()) },
                    valueRange = 1f..10f,
                    steps = 8,
                )
            }

            SettingCard(
                title = "背景自動連線",
                description = "保持開啟,即使沒打開 App,你的手機也會幫附近的人接力傳遞訊息。",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (state.serviceAutoStart) "已開啟" else "已關閉",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.serviceAutoStart,
                        onCheckedChange = viewModel::onServiceAutoStartChange,
                    )
                }
            }

            SettingCard(
                title = "本機識別碼",
                description = "這是你裝置專屬的代碼。可以唸給親友核對,確認掛你暱稱的訊息真的來自你的手機。",
            ) {
                Text(
                    text = state.deviceFingerprint,
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            OutlinedButton(
                onClick = viewModel::onClearHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .heightIn(min = 56.dp),
            ) {
                Text("清除這個頻道的聊天紀錄", style = MaterialTheme.typography.labelLarge)
            }

            SettingCard(
                title = "重設我的身分",
                description = "重新產生一組全新的識別碼,讓你之後的訊息無法被連結到過去的活動。如果擔心手機被盯上或被沒收,可以用這個功能「換一個身分」。",
            ) {
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) {
                    Text(
                        text = "重設身分(產生新識別碼)",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmergencyRed,
                    )
                }
            }

            SettingCard(
                title = "緊急清除全部資料",
                description = "立即刪除這台手機上的所有訊息、頻道密碼與身分金鑰,並關閉 App。資料無法復原。當手機可能被搜查或沒收時使用。",
            ) {
                Button(
                    onClick = { showWipeDialog = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                ) {
                    Text("緊急清除", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ResetIdentityDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("確定要重設身分嗎?") },
        text = {
            Text(
                text = "這會做以下三件事,而且無法復原:\n\n" +
                    "・產生全新的識別碼(舊的會永久刪除)\n" +
                    "・清除本機的聊天紀錄與信任名單\n" +
                    "・其他人會看到你的暱稱「換了裝置」,可能短暫出現「疑似冒用」的提醒\n\n" +
                    "建議同時把暱稱也換掉,匿名效果更好。",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("確定重設", color = EmergencyRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun PanicWipeDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("確定要清除全部資料嗎?") },
        text = {
            Text(
                text = "這會立刻刪除這台手機上的所有資料,而且完全無法復原:\n\n" +
                    "・全部聊天訊息\n" +
                    "・所有頻道的密碼\n" +
                    "・你的身分金鑰\n\n" +
                    "清除後 App 會自動關閉。請只在手機可能被搜查或沒收時使用。",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("立即清除", color = EmergencyRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun SettingCard(
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            content()
        }
    }
}
