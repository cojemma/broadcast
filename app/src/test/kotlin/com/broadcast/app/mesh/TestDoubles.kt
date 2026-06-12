package com.broadcast.app.mesh

import com.broadcast.app.crypto.SignatureVerifier
import com.broadcast.app.data.local.MessageDao
import com.broadcast.app.data.local.MessageEntity
import com.broadcast.app.data.local.TrustedIdentityDao
import com.broadcast.app.data.local.TrustedIdentityEntity
import java.util.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

internal class FakeMessageDao : MessageDao {
    val stored = mutableMapOf<String, MessageEntity>()

    override suspend fun insert(message: MessageEntity): Long =
        if (stored.containsKey(message.id)) -1L
        else {
            stored[message.id] = message
            1L
        }

    override fun observeByChannel(channelId: String): Flow<List<MessageEntity>> = flowOf(emptyList())
    override suspend fun exists(id: String): Boolean = stored.containsKey(id)
    override suspend fun deleteOlderThan(cutoff: Long) = Unit
    override suspend fun trimToLimit(limit: Int) = Unit
    override suspend fun clearAll() = Unit
    override suspend fun clearChannel(channelId: String) = Unit
}

internal class FakeTrustedIdentityDao : TrustedIdentityDao {
    val identities = mutableMapOf<String, TrustedIdentityEntity>()

    override suspend fun getByNickname(nickname: String): TrustedIdentityEntity? = identities[nickname]

    override suspend fun upsert(identity: TrustedIdentityEntity) {
        identities[identity.nickname] = identity
    }

    override suspend fun deleteByNickname(nickname: String) {
        identities.remove(nickname)
    }

    override suspend fun clearAll() {
        identities.clear()
    }
}

internal class RecordingTransport : MeshTransport {
    data class Broadcast(val frame: ByteArray, val excludeEndpointId: String?)

    val broadcasts = mutableListOf<Broadcast>()

    override fun broadcastFrame(frame: ByteArray, excludeEndpointId: String?) {
        broadcasts.add(Broadcast(frame, excludeEndpointId))
    }
}

/** Accepts only signatures equal to "sig:<publicKey>" over a non-empty payload. */
internal val fakeVerifier = SignatureVerifier { publicKey, message, signature ->
    signature.contentEquals("sig:$publicKey".toByteArray()) && message.isNotEmpty()
}

internal fun testWire(
    id: String = "id-1",
    channelId: String = "public",
    nickname: String = "alice",
    publicKey: String = "KEY_A",
    timestamp: Long = 0L,
    priority: Int = 0,
    ttl: Int = WireMessage.DEFAULT_TTL,
    content: String = "hello",
    validSignature: Boolean = true,
): WireMessage {
    val signature = if (validSignature) "sig:$publicKey".toByteArray() else "forged".toByteArray()
    return WireMessage(
        id = id,
        channelId = channelId,
        nickname = nickname,
        publicKey = publicKey,
        timestamp = timestamp,
        priority = priority,
        ttl = ttl,
        content = content,
        signature = Base64.getEncoder().encodeToString(signature),
    )
}
