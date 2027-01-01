package com.starxi.meowledger

import android.app.Application
import com.starxi.meowledger.data.LedgerDatabase
import com.starxi.meowledger.data.LedgerRepository
import com.starxi.meowledger.data.UserPreferences
import com.starxi.meowledger.service.KeepAliveForegroundService
import com.starxi.meowledger.service.LedgerNotificationHelper
import com.starxi.meowledger.voice.VoiceFeedbackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MeowLedgerApp : Application() {
    lateinit var database: LedgerDatabase
        private set
    lateinit var preferences: UserPreferences
        private set
    lateinit var voiceManager: VoiceFeedbackManager
        private set
    lateinit var repository: LedgerRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = LedgerDatabase.getInstance(this)
        preferences = UserPreferences(this)
        voiceManager = VoiceFeedbackManager(this)
        repository = LedgerRepository(this, database, preferences, voiceManager)

        LedgerNotificationHelper.ensureChannel(this)
        if (preferences.settings.value.keepAliveForegroundEnabled) {
            KeepAliveForegroundService.start(this)
        }
        appScope.launch {
            repository.ensureBuiltInRulesSeeded()
        }
    }

    override fun onTerminate() {
        voiceManager.release()
        super.onTerminate()
    }
}
