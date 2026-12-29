package com.simorgh

import android.app.Application
import com.simorgh.data.DataStoreRepository
import com.simorgh.notifications.NotificationScheduleManager
import com.simorgh.ui.theme.ThemeSettings
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SimorghApplication : Application() {

  @Inject lateinit var dataStoreRepository: DataStoreRepository
  @Inject lateinit var notificationScheduleManager: NotificationScheduleManager

  override fun onCreate() {
    super.onCreate()
    // Initialize the notification schedule manager to load the scheduled notifications from the
    // disk.
    notificationScheduleManager.initialize()

    // Load saved theme.
    ThemeSettings.themeOverride.value = dataStoreRepository.readTheme()
    ThemeSettings.aiChatNamingEnabled.value = dataStoreRepository.readAiChatNamingEnabled()

    FirebaseApp.initializeApp(this)
  }
}


