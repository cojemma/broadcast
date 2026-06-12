package com.broadcast.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.broadcast.app.data.local.MessageEntity
import com.broadcast.app.data.local.PRIORITY_EMERGENCY
import com.broadcast.app.ui.ViewModelFactory
import com.broadcast.app.ui.theme.EmergencyRed
import com.broadcast.app.ui.theme.TrustWarningAmber
import com.broadcast.app.util.MAX_MESSAGE_LENGTH
import java.text.SimpleDateFormat
import java.util.Calendar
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
    val listState = rememberLazyListState()

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    // Keep the newest message in view as messages arrive.
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.channelName, style = MaterialTheme.typography.titleLarge)
                        ConnectionStatus(peerCount = state.connectedPeerCount)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenChannels, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Filled.Menu, contentDescription = "切換頻道")
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Filled.Settings, contentDescription = "設定")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) { Snackbar(it) } },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (state.messages.isEmpty()) {
                EmptyState(modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                ) {
                    items(state.messages, key = { it.id }) { message ->
                        MessageBubble(message)
                    }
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
private fun ConnectionStatus(peerCount: Int) {
    val connected = peerCount > 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(
                    color = if (connected) Color(0xFF2E7D32) else Color(0xFF9E9E9E),
                    shape = CircleShape,
                ),
        )
        Text(
            text = if (connected) " 已連接 $peerCount 台手機" else " 正在尋找附近的手機…",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = "目前還沒有訊息。\n\n附近裝有此 App 的手機會自動連線,不需要網路或電話訊號。連上後,這裡會出現大家的訊息。",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessageBubble(message: MessageEntity) {
    val isEmergency = message.priority == PRIORITY_EMERGENCY
    val isOwn = message.isOwnMessage

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = if (isOwn) Arrangement.End else Arrangement.Start,
    ) {
        Card(
            modifier = Modifier.widthIn(max = 320.dp),
            colors = when {
                isEmergency -> CardDefaults.cardColors(
                    containerColor = EmergencyRed.copy(alpha = 0.12f),
                )
                isOwn -> CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                )
                else -> CardDefaults.cardColors()
            },
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isEmergency) {
                        Text("🆘", modifier = Modifier.padding(end = 6.dp))
                    }
                    Text(
                        text = if (isOwn) "我" else message.senderNickname,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isEmergency) EmergencyRed else MaterialTheme.colorScheme.primary,
                    )
                    if (message.isOfficial) {
                        Text(
                            text = " ✓ 官方",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Text(
                    text = if (message.isEncrypted && message.content.isBlank()) {
                        "🔒 已加密(沒有這個頻道的密碼,無法顯示)"
                    } else {
                        message.content
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isEmergency) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 4.dp),
                )

                if (message.trustWarning) {
                    Text(
                        text = "⚠️ 注意:這個暱稱換了裝置,可能有人冒用",
                        style = MaterialTheme.typography.labelSmall,
                        color = TrustWarningAmber,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                Text(
                    text = formatTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp).align(Alignment.End),
                )
            }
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
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        FilterChip(
            selected = isEmergency,
            onClick = onToggleEmergency,
            label = {
                Text(
                    text = if (isEmergency) "🆘 緊急訊息(再按一下取消)" else "🆘 標記為緊急訊息",
                    style = MaterialTheme.typography.labelLarge,
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = EmergencyRed.copy(alpha = 0.15f),
                selectedLabelColor = EmergencyRed,
            ),
            modifier = Modifier.heightIn(min = 48.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextField(
                value = text,
                onValueChange = { if (it.length <= MAX_MESSAGE_LENGTH) onTextChange(it) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("輸入訊息…") },
                textStyle = MaterialTheme.typography.bodyLarge,
                supportingText = { Text("${text.length}/$MAX_MESSAGE_LENGTH 字") },
            )
            Button(
                onClick = onSend,
                modifier = Modifier.heightIn(min = 56.dp),
                colors = if (isEmergency) {
                    ButtonDefaults.buttonColors(containerColor = EmergencyRed)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Text(" 發送", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun formatTime(timestamp: Long): String {
    val messageDay = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance()
    val sameDay = messageDay.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
        messageDay.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "M月d日 HH:mm"
    return SimpleDateFormat(pattern, Locale.TAIWAN).format(Date(timestamp))
}
