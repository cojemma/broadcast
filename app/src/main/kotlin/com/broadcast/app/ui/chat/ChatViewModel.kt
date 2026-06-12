package com.broadcast.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.broadcast.app.data.local.ChannelDao
import com.broadcast.app.data.local.PRIORITY_EMERGENCY
import com.broadcast.app.data.local.PRIORITY_NORMAL
import com.broadcast.app.data.local.PUBLIC_CHANNEL_ID
import com.broadcast.app.data.prefs.SettingsDataStore
import com.broadcast.app.data.repository.MessageRepository
import com.broadcast.app.data.repository.SendResult
import com.broadcast.app.service.MeshSessionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: MessageRepository,
    private val settingsDataStore: SettingsDataStore,
    private val channelDao: ChannelDao,
) : ViewModel() {

    private val inputState = MutableStateFlow("")
    private val emergencyState = MutableStateFlow(false)
    private val errorState = MutableStateFlow<String?>(null)

    private val channelIdFlow = settingsDataStore.preferences
        .map { it.currentChannelId }
        .distinctUntilChanged()

    private val channelNameFlow = channelIdFlow.map { id ->
        if (id == PUBLIC_CHANNEL_ID) "公開廣播" else channelDao.getById(id)?.displayName ?: id
    }

    val uiState: StateFlow<ChatUiState> = combine(
        channelIdFlow.flatMapLatest { repository.observeChannelMessages(it) },
        settingsDataStore.preferences,
        inputState,
        emergencyState,
        errorState,
    ) { messages, prefs, input, emergency, error ->
        ChatUiState(
            messages = messages,
            nickname = prefs.nickname,
            inputText = input,
            isEmergency = emergency,
            ttl = prefs.ttl,
            channelId = prefs.currentChannelId,
            errorMessage = error,
        )
    }.combine(channelNameFlow) { state, channelName ->
        state.copy(channelName = channelName)
    }.combine(MeshSessionState.connectedPeerCount) { state, peerCount ->
        state.copy(connectedPeerCount = peerCount)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState())

    fun onInputChange(text: String) {
        inputState.value = text
    }

    fun onToggleEmergency() {
        emergencyState.value = !emergencyState.value
    }

    fun onSend() {
        val state = uiState.value
        val priority = if (emergencyState.value) PRIORITY_EMERGENCY else PRIORITY_NORMAL
        viewModelScope.launch {
            when (repository.sendMessage(state.channelId, state.inputText, state.nickname, priority, state.ttl)) {
                SendResult.Success -> {
                    inputState.value = ""
                    emergencyState.value = false
                    errorState.value = null
                }
                SendResult.Empty -> Unit
                SendResult.TooLong -> errorState.value = "訊息超過 280 字"
                SendResult.RateLimited -> errorState.value = "發送過於頻繁,請稍候再試"
                SendResult.ReservedNickname -> errorState.value = "此暱稱保留給官方來源,請至設定更換暱稱"
                SendResult.MissingChannelKey -> errorState.value = "沒有此頻道的金鑰,請重新加入頻道"
            }
        }
    }

    fun dismissError() {
        errorState.value = null
    }
}
