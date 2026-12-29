package com.simorgh.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.EntryPointAccessors

/**
 * Reschedules all notifications after the device boots up, and whenever the
 * wall clock the alarms were computed against changes underneath them:
 * timezone change, manual clock change, or an app update. Alarms are set in
 * local wall-clock time (RTC_WAKEUP), so without this a daily 8:00 reminder
 * keeps firing at the old timezone's 8:00 until the next reboot.
 */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (
      intent.action == Intent.ACTION_BOOT_COMPLETED ||
        intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
        intent.action == Intent.ACTION_TIME_CHANGED ||
        intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
    ) {
      Log.d(TAG, "Received ${intent.action}, rescheduling notifications")
      try {
        val entryPoint =
          EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationScheduleManagerEntryPoint::class.java,
          )
        entryPoint.notificationScheduleManager().rescheduleAllNotifications()
      } catch (e: Exception) {
        Log.e(TAG, "Failed to reschedule notifications", e)
      }
    }
  }

  companion object {
    private const val TAG = "BootReceiver"
  }
}

