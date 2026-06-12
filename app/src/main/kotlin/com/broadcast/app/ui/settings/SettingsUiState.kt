package com.broadcast.app.ui.settings

data class SettingsUiState(
    val nickname: String = "",
    val ttl: Int = 5,
    val serviceAutoStart: Boolean = true,
    val deviceFingerprint: String = "",
)
