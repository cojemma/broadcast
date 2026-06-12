package com.broadcast.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.broadcast.app.crypto.KeyManager
import com.broadcast.app.data.local.PUBLIC_CHANNEL_ID
import com.broadcast.app.data.prefs.SettingsDataStore
import com.broadcast.app.data.repository.MessageRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsDataStore: SettingsDataStore,
    private val repository: MessageRepository,
    private val keyManager: KeyManager,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = settingsDataStore.preferences.map { prefs ->
        SettingsUiState(
            nickname = prefs.nickname,
            ttl = prefs.ttl,
            serviceAutoStart = prefs.serviceAutoStart,
            deviceFingerprint = keyManager.fingerprint(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun onNicknameChange(nickname: String) {
        viewModelScope.launch { settingsDataStore.setNickname(nickname) }
    }

    fun onTtlChange(ttl: Int) {
        viewModelScope.launch { settingsDataStore.setTtl(ttl) }
    }

    fun onServiceAutoStartChange(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setServiceAutoStart(enabled) }
    }

    fun onClearHistory() {
        viewModelScope.launch { repository.clearChannel(PUBLIC_CHANNEL_ID) }
    }
}
