package com.broadcast.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.broadcast.app.ui.ViewModelFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = ViewModelFactory),
) {
    val state by viewModel.uiState.collectAsState()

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
        Column(modifier = Modifier.fillMaxWidth().padding(padding).padding(16.dp)) {
            Text("暱稱")
            OutlinedTextField(
                value = state.nickname,
                onValueChange = viewModel::onNicknameChange,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Mesh 轉發 TTL: ${state.ttl}", modifier = Modifier.padding(top = 16.dp))
            Slider(
                value = state.ttl.toFloat(),
                onValueChange = { viewModel.onTtlChange(it.toInt()) },
                valueRange = 1f..10f,
                steps = 8,
            )

            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text("背景 Mesh 服務自動啟動", modifier = Modifier.weight(1f, fill = true))
                Switch(
                    checked = state.serviceAutoStart,
                    onCheckedChange = viewModel::onServiceAutoStartChange,
                )
            }

            Text(
                text = "本機身份指紋: ${state.deviceFingerprint}",
                modifier = Modifier.padding(top = 16.dp),
            )

            Button(
                onClick = viewModel::onClearHistory,
                modifier = Modifier.padding(top = 24.dp),
            ) {
                Text("清除聊天歷史")
            }
        }
    }
}
