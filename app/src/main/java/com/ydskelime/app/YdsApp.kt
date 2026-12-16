package com.ydskelime.app

import android.app.Application
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.reminder.Reminders

class YdsApp : Application() {
    val repository: Repository by lazy { Repository(this, AppDatabase.create(this), settings.studySize, settings) }
    val settings: SettingsStore by lazy { SettingsStore.create(this) }
    val reminders: Reminders by lazy { Reminders(this, settings) }

    override fun onCreate() {
        super.onCreate()
        Reminders.createChannel(this)
    }
}
