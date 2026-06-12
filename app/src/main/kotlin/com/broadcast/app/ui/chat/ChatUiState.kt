package com.broadcast.app.ui.chat

import com.broadcast.app.data.local.MessageEntity

data class ChatUiState(
    val messages: List<MessageEntity> = emptyList(),
    val nickname: String = "",
    val inputText: String = "",
    val isEmergency: Boolean = false,
    val ttl: Int = 5,
    val channelId: String = "public",
    val channelName: String = "公開廣播",
    val connectedPeerCount: Int = 0,
    val errorMessage: String? = null,
)
