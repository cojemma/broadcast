package com.broadcast.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ChannelType {
    PUBLIC,
    PRIVATE,
}

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey val channelId: String,
    val displayName: String,
    val type: ChannelType,
    val joinedAt: Long,
)
