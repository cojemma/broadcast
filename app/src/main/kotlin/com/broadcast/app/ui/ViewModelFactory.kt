package com.broadcast.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.broadcast.app.BroadcastApplication
import com.broadcast.app.ui.channels.ChannelsViewModel
import com.broadcast.app.ui.chat.ChatViewModel
import com.broadcast.app.ui.settings.SettingsViewModel

object ViewModelFactory : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as BroadcastApplication
        @Suppress("UNCHECKED_CAST")
        return when (modelClass) {
            ChatViewModel::class.java -> ChatViewModel(
                repository = app.messageRepository,
                settingsDataStore = app.settingsDataStore,
                channelDao = app.database.channelDao(),
            ) as T
            ChannelsViewModel::class.java -> ChannelsViewModel(
                channelDao = app.database.channelDao(),
                channelCrypto = app.channelCrypto,
                settingsDataStore = app.settingsDataStore,
            ) as T
            SettingsViewModel::class.java -> SettingsViewModel(
                settingsDataStore = app.settingsDataStore,
                repository = app.messageRepository,
                keyManager = app.keyManager,
                trustedIdentityDao = app.database.trustedIdentityDao(),
            ) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: $modelClass")
        }
    }
}
