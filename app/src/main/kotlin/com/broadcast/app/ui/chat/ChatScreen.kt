package com.broadcast.app.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.broadcast.app.data.local.MessageEntity
import com.broadcast.app.data.local.PRIORITY_EMERGENCY
import com.broadcast.app.ui.ViewModelFactory
import com.broadcast.app.ui.theme.EmergencyRed
import com.broadcast.app.ui.theme.TrustWarningAmber
import com.broadcast.app.util.MAX_MESSAGE_LENGTH
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onOpenSettings: () -> Unit,
    onOpenChannels: () -> Unit,
    viewModel: ChatViewModel = viewModel(factory = ViewModelFactory),
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${state.channelName} · 已連線 ${state.connectedPeerCount}") },
                actions = {
                    IconButton(onClick = onOpenChannels) {
                        Icon(Icons.Filled.Menu, contentDescription = "頻道")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "設定")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) { Snackbar(it) } },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp),
                reverseLayout = false,
            ) {
                items(state.messages) { message ->
                    MessageBubble(message)
                }
            }

            ChatInputBar(
                text = state.inputText,
                isEmergency = state.isEmergency,
                onTextChange = viewModel::onInputChange,
                onToggleEmergency = viewModel::onToggleEmergency,
                onSend = viewModel::onSend,
            )
        }
    }
}

@Composable
private fun MessageBubble(message: MessageEntity) {
    val isEmergency = message.priority == PRIORITY_EMERGENCY
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = if (isEmergency) {
            CardDefaults.cardColors(containerColor = EmergencyRed.copy(alpha = 0.15f))
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isEmergency) {
                    Text("🆘", modifier = Modifier.padding(end = 4.dp))
                }
                Text(
                    text = message.senderNickname,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isEmergency) EmergencyRed else MaterialTheme.colorScheme.primary,
                )
                if (message.isOfficial) {
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = "✓ 官方",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (message.trustWarning) {
                    Spacer(modifier = Modifier.size(4.dp))
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = "身份可能被冒充",
                        tint = TrustWarningAmber,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text(
                text = if (message.isEncrypted && message.content.isBlank()) {
                    "🔒 已加密(無金鑰)"
                } else {
                    message.content
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ChatInputBar(
    text: String,
    isEmergency: Boolean,
    onTextChange: (String) -> Unit,
    onToggleEmergency: () -> Unit,
    onSend: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = isEmergency,
            onClick = onToggleEmergency,
            label = { Text("🆘 緊急") },
        )
        TextField(
            value = text,
            onValueChange = { if (it.length <= MAX_MESSAGE_LENGTH) onTextChange(it) },
            modifier = Modifier.weight(1f),
            placeholder = { Text("輸入訊息...") },
            supportingText = { Text("${text.length}/$MAX_MESSAGE_LENGTH") },
        )
        IconButton(onClick = onSend) {
            Text("發送")
        }
    }
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
