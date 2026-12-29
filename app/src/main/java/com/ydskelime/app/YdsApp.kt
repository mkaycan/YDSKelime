package com.ydskelime.app

import android.app.Application
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.reminder.Reminders

class YdsApp : Application() {
    private val database: AppDatabase by lazy { AppDatabase.create(this) }
    val settings: SettingsStore by lazy { SettingsStore.create(this) }
    val cloudSync: CloudSyncManager by lazy { CloudSyncManager(this, database, settings) }
    val repository: Repository by lazy {
        Repository(
            context = this,
            db = database,
            studySize = settings.studySize,
            settings = settings,
            onLocalMutation = { cloudSync.notifyLocalChange() },
            onGuestUsage = { cloudSync.recordGuestUsage(it) },
        )
    }
    val reminders: Reminders by lazy { Reminders(this, settings) }

    override fun onCreate() {
        super.onCreate()
        Reminders.createChannel(this)
    }
}
