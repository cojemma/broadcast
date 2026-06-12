package com.broadcast.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val NICKNAME = stringPreferencesKey("nickname")
        val TTL = intPreferencesKey("ttl")
        val SERVICE_AUTO_START = booleanPreferencesKey("service_auto_start")
        val CURRENT_CHANNEL_ID = stringPreferencesKey("current_channel_id")
    }

    val preferences: Flow<UserPreferences> = context.settingsStore.data.map { prefs ->
        UserPreferences(
            nickname = prefs[Keys.NICKNAME] ?: defaultNickname(),
            ttl = prefs[Keys.TTL] ?: 5,
            serviceAutoStart = prefs[Keys.SERVICE_AUTO_START] ?: true,
            currentChannelId = prefs[Keys.CURRENT_CHANNEL_ID] ?: "public",
        )
    }

    suspend fun setCurrentChannel(channelId: String) {
        context.settingsStore.edit { it[Keys.CURRENT_CHANNEL_ID] = channelId }
    }

    suspend fun setNickname(nickname: String) {
        context.settingsStore.edit { it[Keys.NICKNAME] = nickname }
    }

    suspend fun setTtl(ttl: Int) {
        context.settingsStore.edit { it[Keys.TTL] = ttl.coerceIn(1, 10) }
    }

    suspend fun setServiceAutoStart(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.SERVICE_AUTO_START] = enabled }
    }

    private fun defaultNickname(): String = "Anon-${(1000..9999).random()}"
}
