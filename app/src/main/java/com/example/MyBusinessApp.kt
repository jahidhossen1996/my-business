package com.example

import android.app.Application
import com.example.data.db.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.BusinessRepository
import com.example.notifications.BusinessNotificationHelper

class MyBusinessApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: BusinessRepository by lazy { BusinessRepository(database) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }

    override fun onCreate() {
        super.onCreate()
        BusinessNotificationHelper.ensureChannel(this)
    }
}
