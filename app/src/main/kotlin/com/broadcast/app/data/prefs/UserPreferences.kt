package com.broadcast.app.data.prefs

data class UserPreferences(
    val nickname: String,
    val ttl: Int = 5,
    val serviceAutoStart: Boolean = true,
    val currentChannelId: String = "public",
)
