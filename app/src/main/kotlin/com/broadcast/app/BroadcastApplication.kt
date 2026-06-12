package com.broadcast.app

import android.app.Application
import com.broadcast.app.crypto.ChannelCrypto
import com.broadcast.app.crypto.KeyManager
import com.broadcast.app.crypto.OfficialKeys
import com.broadcast.app.data.local.AppDatabase
import com.broadcast.app.data.local.DatabaseKeyProvider
import com.broadcast.app.data.prefs.SettingsDataStore
import com.broadcast.app.data.repository.MessageRepository
import com.broadcast.app.data.repository.MessageRepositoryImpl
import com.broadcast.app.mesh.FloodGuard
import com.broadcast.app.mesh.IncomingMessageProcessor

class BroadcastApplication : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var settingsDataStore: SettingsDataStore
        private set

    lateinit var keyManager: KeyManager
        private set

    lateinit var channelCrypto: ChannelCrypto
        private set

    lateinit var messageRepository: MessageRepository
        private set

    /** Verification pipeline for every frame the mesh layer (Phase 2) receives. */
    lateinit var incomingMessageProcessor: IncomingMessageProcessor
        private set

    override fun onCreate() {
        super.onCreate()
        val passphrase = DatabaseKeyProvider(this).getOrCreatePassphrase()
        database = AppDatabase.getInstance(this, passphrase)
        passphrase.fill(0) // Room/SQLCipher hold their own copy now.
        settingsDataStore = SettingsDataStore(this)
        keyManager = KeyManager(this)
        channelCrypto = ChannelCrypto(this)
        val officialKeys = OfficialKeys.BUNDLED
        messageRepository = MessageRepositoryImpl(
            messageDao = database.messageDao(),
            keyManager = keyManager,
            officialKeys = officialKeys,
            channelCipher = channelCrypto,
        )
        incomingMessageProcessor = IncomingMessageProcessor(
            messageDao = database.messageDao(),
            trustedIdentityDao = database.trustedIdentityDao(),
            verifier = keyManager::verify,
            fingerprintOf = keyManager::fingerprintOf,
            officialKeys = officialKeys,
            floodGuard = FloodGuard(),
            channelCipher = channelCrypto,
        )
    }
}
