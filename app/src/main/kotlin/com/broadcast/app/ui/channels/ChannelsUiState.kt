package com.broadcast.app.ui.channels

import com.broadcast.app.data.local.ChannelEntity

data class ChannelsUiState(
    val channels: List<ChannelEntity> = emptyList(),
    val currentChannelId: String = "public",
    val joinName: String = "",
    val joinPassword: String = "",
    val errorMessage: String? = null,
)
