package com.simorgh.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.EntryPointAccessors

/**
 * Reschedules all notifications after the device boots up.
 *
 * This receiver is triggered by the ACTION_BOOT_COMPLETED broadcast.
 */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
      Log.d(TAG, "Boot completed received, rescheduling notifications")
      try {
        val entryPoint =
          EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationScheduleManagerEntryPoint::class.java,
          )
        entryPoint.notificationScheduleManager().rescheduleAllNotifications()
      } catch (e: Exception) {
        Log.e(TAG, "Failed to reschedule notifications on boot", e)
      }
    }
  }

  companion object {
    private const val TAG = "BootReceiver"
  }
}

