package com.broadcast.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.broadcast.app.crypto.KeyManager
import com.broadcast.app.data.local.PUBLIC_CHANNEL_ID
import com.broadcast.app.data.local.TrustedIdentityDao
import com.broadcast.app.data.prefs.SettingsDataStore
import com.broadcast.app.data.repository.MessageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val settingsDataStore: SettingsDataStore,
    private val repository: MessageRepository,
    private val keyManager: KeyManager,
    private val trustedIdentityDao: TrustedIdentityDao,
) : ViewModel() {

    // Bumped after an identity reset so the derived fingerprint is recomputed
    // (the preferences flow alone wouldn't re-emit on a key change).
    private val identityRevision = MutableStateFlow(0)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsDataStore.preferences,
        identityRevision,
    ) { prefs, _ ->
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

    /**
     * "Burns" this device's identity: generates a fresh keypair so future
     * messages can't be linked to past activity (SECURITY_RISKS R2). Also
     * clears the local TOFU records so a stale fingerprint for the user's own
     * nickname doesn't linger, and wipes local history that still carries the
     * old public key. Peers will see the new key under the same nickname and
     * show a "possible impersonation" warning — the UI must say so.
     */
    fun onResetIdentity() {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { keyManager.rotateIdentity() }
            trustedIdentityDao.clearAll()
            repository.clearChannel(PUBLIC_CHANNEL_ID)
            identityRevision.value += 1
        }
    }
}
