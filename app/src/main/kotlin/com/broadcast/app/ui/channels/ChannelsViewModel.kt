package com.broadcast.app.ui.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.broadcast.app.crypto.ChannelCrypto
import com.broadcast.app.data.local.ChannelDao
import com.broadcast.app.data.local.ChannelEntity
import com.broadcast.app.data.local.ChannelType
import com.broadcast.app.data.local.PUBLIC_CHANNEL_ID
import com.broadcast.app.data.prefs.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChannelsViewModel(
    private val channelDao: ChannelDao,
    private val channelCrypto: ChannelCrypto,
    private val settingsDataStore: SettingsDataStore,
) : ViewModel() {

    private val joinNameState = MutableStateFlow("")
    private val joinPasswordState = MutableStateFlow("")
    private val errorState = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ChannelsUiState> = combine(
        channelDao.observeAll(),
        settingsDataStore.preferences,
        joinNameState,
        joinPasswordState,
        errorState,
    ) { channels, prefs, joinName, joinPassword, error ->
        ChannelsUiState(
            channels = channels.filter { it.type == ChannelType.PRIVATE },
            currentChannelId = prefs.currentChannelId,
            joinName = joinName,
            joinPassword = joinPassword,
            errorMessage = error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChannelsUiState())

    fun onJoinNameChange(value: String) {
        joinNameState.value = value
    }

    fun onJoinPasswordChange(value: String) {
        joinPasswordState.value = value
    }

    /** Create-or-join: same name+password converges on the same channel everywhere. */
    fun onJoinChannel() {
        val name = joinNameState.value.trim()
        val password = joinPasswordState.value
        if (name.isEmpty() || password.isEmpty()) {
            errorState.value = "請輸入頻道名稱與密碼"
            return
        }
        viewModelScope.launch {
            val channelId = channelCrypto.joinChannel(name, password.toCharArray())
            channelDao.upsert(
                ChannelEntity(
                    channelId = channelId,
                    displayName = name,
                    type = ChannelType.PRIVATE,
                    joinedAt = System.currentTimeMillis(),
                )
            )
            settingsDataStore.setCurrentChannel(channelId)
            joinNameState.value = ""
            joinPasswordState.value = ""
            errorState.value = null
        }
    }

    fun onSelectChannel(channelId: String) {
        viewModelScope.launch { settingsDataStore.setCurrentChannel(channelId) }
    }

    /** Removes the channel locally: key + listing. Messages remain until retention. */
    fun onLeaveChannel(channel: ChannelEntity) {
        viewModelScope.launch {
            channelCrypto.forgetChannel(channel.channelId)
            channelDao.delete(channel)
            if (uiState.value.currentChannelId == channel.channelId) {
                settingsDataStore.setCurrentChannel(PUBLIC_CHANNEL_ID)
            }
        }
    }

    fun dismissError() {
        errorState.value = null
    }
}
