package com.broadcast.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

class Converters {
    @TypeConverter
    fun fromChannelType(type: ChannelType): String = type.name

    @TypeConverter
    fun toChannelType(value: String): ChannelType = ChannelType.valueOf(value)
}

@Database(
    entities = [MessageEntity::class, ChannelEntity::class, TrustedIdentityEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao
    abstract fun channelDao(): ChannelDao
    abstract fun trustedIdentityDao(): TrustedIdentityDao

    companion object {
        // SQLCipher-encrypted store (SECURITY_RISKS R4). A new filename, separate
        // from the old plaintext "broadcast.db", so the encrypted helper never
        // tries to open a plaintext file. The pre-encryption DB had no real users
        // (still in development), so we start the encrypted store at version 1 and
        // delete any leftover plaintext file rather than migrating it.
        const val DB_NAME = "broadcast_enc.db"
        private const val LEGACY_PLAINTEXT_DB = "broadcast.db"

        @Volatile
        private var instance: AppDatabase? = null

        /**
         * @param passphrase SQLCipher key from [DatabaseKeyProvider]. The caller
         *   owns it; this method zeroes its working copy after the helper is built.
         */
        fun getInstance(context: Context, passphrase: ByteArray): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext, passphrase).also { instance = it }
            }

        private fun build(context: Context, passphrase: ByteArray): AppDatabase {
            System.loadLibrary("sqlcipher")
            deleteLegacyPlaintextDb(context)
            // Copy the key: SupportOpenHelperFactory zeroes the array it is given,
            // but the caller still needs its own copy intact.
            val keyCopy = passphrase.copyOf()
            return Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
                .openHelperFactory(SupportOpenHelperFactory(keyCopy))
                .build()
        }

        private fun deleteLegacyPlaintextDb(context: Context) {
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                context.getDatabasePath(LEGACY_PLAINTEXT_DB + suffix).takeIf { it.exists() }?.delete()
            }
        }

        /** Closes and forgets the singleton so a panic wipe can delete the file. */
        @Synchronized
        fun closeAndClear(context: Context) {
            instance?.close()
            instance = null
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                context.getDatabasePath(DB_NAME + suffix).takeIf { it.exists() }?.delete()
            }
        }
    }
}
