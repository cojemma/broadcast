package com.broadcast.app.data.repository

import com.broadcast.app.crypto.ChannelCipher
import com.broadcast.app.crypto.KeyManager
import com.broadcast.app.crypto.OfficialKeys
import com.broadcast.app.crypto.SigningPayload
import com.broadcast.app.data.local.MessageDao
import com.broadcast.app.data.local.MessageEntity
import com.broadcast.app.data.local.PRIORITY_EMERGENCY
import com.broadcast.app.data.local.PUBLIC_CHANNEL_ID
import com.broadcast.app.mesh.WireMessage
import com.broadcast.app.service.MeshSessionState
import com.broadcast.app.util.IdGenerator
import com.broadcast.app.util.MAX_MESSAGE_LENGTH
import com.broadcast.app.util.RateLimiter
import java.util.Base64
import kotlinx.coroutines.flow.Flow

class MessageRepositoryImpl(
    private val messageDao: MessageDao,
    private val keyManager: KeyManager,
    private val officialKeys: OfficialKeys = OfficialKeys.BUNDLED,
    private val channelCipher: ChannelCipher = ChannelCipher.None,
    private val rateLimiter: RateLimiter = RateLimiter(),
) : MessageRepository {

    override fun observeChannelMessages(channelId: String): Flow<List<MessageEntity>> =
        messageDao.observeByChannel(channelId)

    override suspend fun sendMessage(
        channelId: String,
        content: String,
        nickname: String,
        priority: Int,
        ttl: Int,
    ): SendResult {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return SendResult.Empty
        if (trimmed.length > MAX_MESSAGE_LENGTH) return SendResult.TooLong

        val ownPublicKey = keyManager.publicKeyBase64()
        val isOfficial = officialKeys.isOfficialKey(ownPublicKey)
        if (!isOfficial && officialKeys.isReservedNickname(nickname)) {
            return SendResult.ReservedNickname
        }

        val now = System.currentTimeMillis()
        if (priority != PRIORITY_EMERGENCY && !rateLimiter.canSend(now)) {
            return SendResult.RateLimited
        }

        // Private channels travel as AES-GCM ciphertext; the signature must
        // cover the bytes that actually go over the wire.
        val isPrivate = channelId != PUBLIC_CHANNEL_ID
        val wireContent = if (isPrivate) {
            channelCipher.encrypt(channelId, trimmed) ?: return SendResult.MissingChannelKey
        } else {
            trimmed
        }

        val id = IdGenerator.newMessageId()
        val payload = SigningPayload.of(
            id = id,
            channelId = channelId,
            senderNickname = nickname,
            senderPublicKey = ownPublicKey,
            timestamp = now,
            priority = priority,
            isEncrypted = isPrivate,
            content = wireContent,
        )
        val signature = Base64.getEncoder().encodeToString(keyManager.sign(payload))

        val entity = MessageEntity(
            id = id,
            channelId = channelId,
            senderNickname = nickname,
            senderPublicKey = ownPublicKey,
            content = trimmed, // own copy stays plaintext; we always hold the key
            isEncrypted = isPrivate,
            timestamp = now,
            receivedAt = now,
            isOwnMessage = true,
            priority = priority,
            trustWarning = false,
            signature = signature,
            isOfficial = isOfficial,
        )
        messageDao.insert(entity)

        if (priority != PRIORITY_EMERGENCY) {
            rateLimiter.recordSend(now)
        }

        applyRetentionPolicy()

        MeshSessionState.meshEngine?.originateMessage(
            WireMessage(
                id = id,
                channelId = channelId,
                nickname = nickname,
                publicKey = ownPublicKey,
                timestamp = now,
                priority = priority,
                isEncrypted = isPrivate,
                ttl = ttl.coerceIn(1, WireMessage.MAX_TTL),
                content = wireContent,
                signature = signature,
            ),
            now,
        )
        return SendResult.Success
    }

    override suspend fun clearChannel(channelId: String) {
        messageDao.clearChannel(channelId)
    }

    override suspend fun applyRetentionPolicy() {
        val cutoff = System.currentTimeMillis() - RETENTION_WINDOW_MS
        messageDao.deleteOlderThan(cutoff)
        messageDao.trimToLimit(MAX_RETAINED_MESSAGES)
    }

    private companion object {
        const val RETENTION_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
        const val MAX_RETAINED_MESSAGES = 500
    }
}
