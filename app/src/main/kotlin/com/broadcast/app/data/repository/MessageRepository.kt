package com.broadcast.app.data.repository

import com.broadcast.app.data.local.MessageEntity
import kotlinx.coroutines.flow.Flow

sealed interface SendResult {
    data object Success : SendResult
    data object TooLong : SendResult
    data object Empty : SendResult
    data object RateLimited : SendResult

    /** Nickname is reserved for an official source and this device's key is not official. */
    data object ReservedNickname : SendResult

    /** Target is a private channel but this device has no key for it. */
    data object MissingChannelKey : SendResult
}

interface MessageRepository {

    fun observeChannelMessages(channelId: String): Flow<List<MessageEntity>>

    /**
     * Validates, signs, and stores a locally-originated message, then hands it
     * to the mesh layer (when the foreground service is running) for broadcast.
     * [ttl] is the user-configured initial hop count (1-10).
     */
    suspend fun sendMessage(
        channelId: String,
        content: String,
        nickname: String,
        priority: Int,
        ttl: Int,
    ): SendResult

    suspend fun clearChannel(channelId: String)

    suspend fun applyRetentionPolicy()
}
