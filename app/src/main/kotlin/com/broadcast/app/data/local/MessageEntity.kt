package com.broadcast.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

const val PUBLIC_CHANNEL_ID = "public"
const val PRIORITY_NORMAL = 0
const val PRIORITY_EMERGENCY = 1

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val channelId: String,
    val senderNickname: String,
    val senderPublicKey: String,
    val content: String,
    val isEncrypted: Boolean,
    val timestamp: Long,
    val receivedAt: Long,
    val isOwnMessage: Boolean,
    val priority: Int,
    val trustWarning: Boolean,
    /** Base64 Ed25519 signature over the canonical signing payload. */
    val signature: String,
    /** Sender key matches a pre-provisioned official key. */
    val isOfficial: Boolean,
)
