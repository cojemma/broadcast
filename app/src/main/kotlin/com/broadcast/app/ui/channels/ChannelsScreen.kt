package com.broadcast.app.ui.channels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.broadcast.app.data.local.PUBLIC_CHANNEL_ID
import com.broadcast.app.ui.ViewModelFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsScreen(
    onBack: () -> Unit,
    viewModel: ChannelsViewModel = viewModel(factory = ViewModelFactory),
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
                title = { Text("頻道") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) { Snackbar(it) } },
    ) { padding ->
        Column(modifier = Modifier.fillMaxWidth().padding(padding).padding(16.dp)) {
            Text("選擇要看的頻道", style = MaterialTheme.typography.titleMedium)
            LazyColumn(modifier = Modifier.weight(1f, fill = false).padding(top = 8.dp)) {
                item {
                    ChannelRow(
                        name = "公開廣播",
                        selected = state.currentChannelId == PUBLIC_CHANNEL_ID,
                        onSelect = {
                            viewModel.onSelectChannel(PUBLIC_CHANNEL_ID)
                            onBack()
                        },
                    )
                }
                items(state.channels, key = { it.channelId }) { channel ->
                    ChannelRow(
                        name = "🔒 ${channel.displayName}",
                        selected = state.currentChannelId == channel.channelId,
                        onSelect = {
                            viewModel.onSelectChannel(channel.channelId)
                            onBack()
                        },
                        onLeave = { viewModel.onLeaveChannel(channel) },
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            Text("建立或加入私密頻道", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "和親友約好一組「頻道名稱+密碼」,輸入相同內容的人就會進到同一個頻道。沒有密碼的人看不到內容,但仍會幫忙傳遞訊息。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            OutlinedTextField(
                value = state.joinName,
                onValueChange = viewModel::onJoinNameChange,
                label = { Text("頻道名稱") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
            )
            OutlinedTextField(
                value = state.joinPassword,
                onValueChange = viewModel::onJoinPasswordChange,
                label = { Text("頻道密碼") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
            )
            Button(
                onClick = viewModel::onJoinChannel,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp),
            ) {
                Text("加入頻道", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ChannelRow(
    name: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onLeave: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (onLeave != null) {
            IconButton(onClick = onLeave) {
                Icon(Icons.Filled.Delete, contentDescription = "離開頻道")
            }
        }
    }
}
