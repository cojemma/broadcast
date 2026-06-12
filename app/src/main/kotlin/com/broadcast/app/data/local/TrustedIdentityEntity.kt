package com.broadcast.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trusted_identities")
data class TrustedIdentityEntity(
    @PrimaryKey val nickname: String,
    val publicKeyFingerprint: String,
    val firstSeenAt: Long,
)
