package com.simorgh.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import dagger.hilt.android.EntryPointAccessors

class NotificationReceiver : BroadcastReceiver() {
  private val DEFAULT_CHANNEL_ID = "simorgh_notification_channel"
  private val DEFAULT_CHANNEL_NAME = "simorgh Notifications"

  override fun onReceive(context: Context, intent: Intent) {
    Log.d(TAG, "onReceive called with intent: $intent")
    val id = intent.getStringExtra(NotificationPendingIntentHelper.EXTRA_ID) ?: ""
    val title =
      intent.getStringExtra(NotificationPendingIntentHelper.EXTRA_TITLE) ?: "Scheduled task"
    val message =
      intent.getStringExtra(NotificationPendingIntentHelper.EXTRA_MESSAGE)
        ?: "Time to complete your task!"
    val deeplink = intent.getStringExtra(NotificationPendingIntentHelper.EXTRA_DEEPLINK) ?: ""
    val channelId =
      intent.getStringExtra(NotificationPendingIntentHelper.EXTRA_CHANNEL_ID) ?: DEFAULT_CHANNEL_ID
    val channelName =
      intent.getStringExtra(NotificationPendingIntentHelper.EXTRA_CHANNEL_NAME)
        ?: DEFAULT_CHANNEL_NAME

    try {
      // Create the intent for when tapping the notification. Scope it to this app
      // so another app claiming the simorgh scheme cannot intercept the tap, and
      // fall back to the launcher intent when there is no deeplink: an ACTION_VIEW
      // with no data resolves to nothing (or a chooser) when tapped.
      val contentIntent =
        if (deeplink.isNotEmpty()) {
          Intent(Intent.ACTION_VIEW, deeplink.toUri()).apply {
            setPackage(context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
          }
        } else {
          (context.packageManager.getLaunchIntentForPackage(context.packageName)
              ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName))
            .apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        }

      val pendingIntent =
        PendingIntent.getActivity(
          context,
          0,
          contentIntent,
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

      val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel =
          NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH)
        notificationManager.createNotificationChannel(channel)
      }

      val notificationBuilder =
        NotificationCompat.Builder(context, channelId)
          .setSmallIcon(android.R.drawable.ic_dialog_info)
          .setContentTitle(title)
          .setContentText(message)
          .setAutoCancel(true)
          .setContentIntent(pendingIntent)
          .setPriority(NotificationCompat.PRIORITY_HIGH)

      // Stable id per reminder: currentTimeMillis().toInt() collided for reminders
      // firing in the same millisecond (one silently replaced the other) and made
      // re-posting the same reminder stack duplicates.
      val notificationId = if (id.isNotEmpty()) id.hashCode() else System.currentTimeMillis().toInt()
      notificationManager.notify(notificationId, notificationBuilder.build())
      // If the notification is not repeating, remove it from the schedule after it is sent.
      if (
        !intent.getBooleanExtra(NotificationPendingIntentHelper.EXTRA_REPEAT_DAILY, false) &&
          id.isNotEmpty()
      ) {
        val entryPoint =
          EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationScheduleManagerEntryPoint::class.java,
          )
        entryPoint.notificationScheduleManager().removeNotification(id)
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to send notification", e)
    }
  }

  companion object {
    private const val TAG = "NotificationReceiver"
  }
}



