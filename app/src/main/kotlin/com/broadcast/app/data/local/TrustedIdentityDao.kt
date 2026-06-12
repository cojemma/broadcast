package com.broadcast.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TrustedIdentityDao {

    @Query("SELECT * FROM trusted_identities WHERE nickname = :nickname LIMIT 1")
    suspend fun getByNickname(nickname: String): TrustedIdentityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(identity: TrustedIdentityEntity)

    @Query("DELETE FROM trusted_identities WHERE nickname = :nickname")
    suspend fun deleteByNickname(nickname: String)

    @Query("DELETE FROM trusted_identities")
    suspend fun clearAll()
}
