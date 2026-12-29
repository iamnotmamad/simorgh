package com.simorgh.notifications

import android.app.AlarmManager
import android.content.Context
import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.Serializer
import com.simorgh.proto.ScheduledNotification
import com.simorgh.proto.ScheduledNotifications
import com.google.protobuf.InvalidProtocolBufferException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Manages the scheduled notifications in the agent chat skill, including loading and saving
// notifications to the disk, and canceling/updating scheduled notifications when they are removed.
// This is a global singleton object, and is thread-safe.
@Singleton
class NotificationScheduleManager
@Inject
constructor(@ApplicationContext private val context: Context) {
  private val dataStore: DataStore<ScheduledNotifications> =
    DataStoreFactory.create(
      serializer = ScheduledNotificationsSerializer,
      // A corrupt .pb must not crash-loop the app forever: reset to defaults.
      corruptionHandler = ReplaceFileCorruptionHandler { ScheduledNotificationsSerializer.defaultValue },
      produceFile = { File(context.filesDir, "scheduled_notifications.pb") },
    )
  private val TAG = "NotificationScheduleManager"

  // Use a coroutine scope for IO operations to avoid blocking the calling thread.
  // limitedParallelism(1) keeps saves in submission order, so an older snapshot can never
  // overwrite a newer one on disk.
  private val coroutineScope = CoroutineScope(Dispatchers.IO.limitedParallelism(1))

  private val _scheduledNotifications = MutableStateFlow<List<ScheduledNotification>>(emptyList())
  val scheduledNotifications = _scheduledNotifications.asStateFlow()

  // Guards the one-time disk load. Mutations must wait for it: previously the load ran
  // asynchronously while schedule/remove operated on the still-empty in-memory list and
  // then saved that list, wiping every previously persisted notification (e.g. when the
  // process was started by an alarm and NotificationReceiver removed the fired one).
  private val loadLock = Any()
  @Volatile private var loaded = false

  init {
    loadNotifications()
  }

  fun initialize() = Unit

  /** Loads the scheduled notifications from the disk, at most once. */
  private fun ensureLoaded() {
    if (loaded) return
    synchronized(loadLock) {
      if (loaded) return
      try {
        val file = File(context.filesDir, "scheduled_notifications.pb")
        if (file.exists()) {
          val data = file.inputStream().use { ScheduledNotifications.parseFrom(it) }
          _scheduledNotifications.value = data.notificationList
        }
      } catch (e: Exception) {
        Log.e(TAG, "Failed to load scheduled notifications", e)
      }
      loaded = true
    }
  }

  private fun loadNotifications() {
    coroutineScope.launch { ensureLoaded() }
  }

  /** Saves the scheduled notifications to the disk. */
  private fun saveNotifications() {
    coroutineScope.launch {
      dataStore.updateData {
        // Read the list here, at write time, not before launching: capturing
        // a snapshot first let a preempted caller launch its save after a
        // concurrent schedule/remove had already saved, and the stale
        // snapshot then overwrote the newer list on disk (the alarm stayed
        // set, but the reminder vanished from storage and after a reboot).
        // Saves run in submission order on the single-threaded scope, and
        // every mutation launches its save after updating the list, so the
        // last save to run always writes a list at least as new as itself.
        ScheduledNotifications.newBuilder()
          .addAllNotification(_scheduledNotifications.value)
          .build()
      }
    }
  }

  /**
   * Schedules a notification and returns true if the notification was scheduled successfully,
   * otherwise returns false.
   */
  fun scheduleNotification(notification: ScheduledNotification): Boolean {
    // Reject out-of-range fields instead of letting Calendar silently roll them over
    // (e.g. hour=25 firing at 01:00 the next day). The per-field ranges are not
    // enough: Feb 31 / Apr 31 / Feb 29 in a non-leap year pass them and lenient
    // Calendar rolls the alarm into the next month, so the reminder fires on a
    // different day than asked with no error for the caller to retry on. A
    // partial date (e.g. month+day without year) is likewise rejected instead
    // of being silently ignored and scheduled for today/tomorrow.
    val dateFieldCount =
      listOf(notification.hasYear(), notification.hasMonth(), notification.hasDay()).count { it }
    if (
      notification.hour !in 0..23 ||
        notification.minute !in 0..59 ||
        (notification.hasMonth() && notification.month !in 1..12) ||
        (notification.hasDay() && notification.day !in 1..31) ||
        dateFieldCount in 1..2 ||
        (dateFieldCount == 3 &&
          !isValidCalendarDate(notification.year, notification.month, notification.day))
    ) {
      Log.e(TAG, "Invalid notification time: $notification")
      return false
    }
    ensureLoaded()
    if (!setAlarmForNotification(notification)) {
      return false
    }
    _scheduledNotifications.update { it + notification }
    saveNotifications()
    return true
  }

  /** True only for a date that exists on the calendar (no Feb 31 roll-over). */
  private fun isValidCalendarDate(year: Int, month: Int, day: Int): Boolean {
    return try {
      Calendar.getInstance()
        .apply {
          isLenient = false
          clear()
          set(Calendar.YEAR, year)
          set(Calendar.MONTH, month - 1)
          set(Calendar.DAY_OF_MONTH, day)
        }
        .timeInMillis
      true
    } catch (e: IllegalArgumentException) {
      false
    }
  }

  /**
   * Computes the next trigger time for [notification], or null when it is a one-shot
   * notification with an explicit date that is already in the past (expired).
   * Daily repeats and date-less notifications roll forward to their next occurrence,
   * however far in the past their anchor date is.
   */
  private fun triggerTimeMillis(notification: ScheduledNotification, nowMillis: Long): Long? {
    val hasDate = notification.hasYear() && notification.hasMonth() && notification.hasDay()
    val calendar =
      Calendar.getInstance().apply {
        timeInMillis = nowMillis
        if (hasDate) {
          set(Calendar.YEAR, notification.year)
          set(Calendar.MONTH, notification.month - 1)
          set(Calendar.DAY_OF_MONTH, notification.day)
        }
        set(Calendar.HOUR_OF_DAY, notification.hour)
        set(Calendar.MINUTE, notification.minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    if (calendar.timeInMillis <= nowMillis) {
      if (!notification.repeatDaily && hasDate) {
        return null
      }
      // Roll forward day by day; adding a single day is not enough when a daily
      // repeat was anchored weeks ago, and a past repeating trigger fires at once.
      while (calendar.timeInMillis <= nowMillis) {
        calendar.add(Calendar.DATE, 1)
      }
    }
    return calendar.timeInMillis
  }

  /**
   * Sets an alarm for a notification. If the notification has a date, the alarm is set for the
   * specified date and time. Otherwise, the alarm is set for the specified time on the current day.
   * If the specified time is in the past, the alarm is set for the specified time on the next day.
   * If repeatDaily is true, the alarm is set to repeat daily.
   *
   * @param notification The notification to schedule.
   * @return True if the notification was scheduled successfully, otherwise false.
   */
  private fun setAlarmForNotification(notification: ScheduledNotification): Boolean {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pendingIntent =
      NotificationPendingIntentHelper.buildNotificationPendingIntent(
        context,
        notification.id,
        notification.title,
        notification.message,
        notification.deeplink,
        notification.repeatDaily,
        notification.hour,
        notification.minute,
        notification.channelId,
        notification.channelName,
      )

    val triggerAtMillis = triggerTimeMillis(notification, System.currentTimeMillis())
    if (triggerAtMillis == null) {
      // A one-shot notification whose date has already passed must not be handed to
      // AlarmManager: an alarm set in the past fires immediately, so an expired
      // reminder would pop up right away (and again on every boot reschedule).
      Log.w(TAG, "Skipping expired one-shot notification ${notification.id}")
      return false
    }

    if (notification.repeatDaily) {
      alarmManager.setRepeating(
        AlarmManager.RTC_WAKEUP,
        triggerAtMillis,
        AlarmManager.INTERVAL_DAY,
        pendingIntent,
      )
    } else {
      alarmManager.setAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP,
        triggerAtMillis,
        pendingIntent,
      )
    }
    return true
  }

  /** Reschedules all loaded notifications. Typically called after device boot. */
  fun rescheduleAllNotifications() {
    coroutineScope.launch {
      try {
        ensureLoaded()
        val expiredIds = mutableSetOf<String>()
        for (notification in _scheduledNotifications.value) {
          if (!setAlarmForNotification(notification)) {
            expiredIds.add(notification.id)
          }
        }
        if (expiredIds.isNotEmpty()) {
          // Drop expired one-shots from storage so they do not linger in the UI
          // and are not retried on the next boot. Filter the in-memory list
          // first: a save already queued reads that list at write time, and
          // filtering only on disk let such a save resurrect the expired
          // entries. Filter inside updateData too so a notification scheduled
          // concurrently is not lost.
          _scheduledNotifications.update { list -> list.filter { it.id !in expiredIds } }
          dataStore.updateData { stored ->
            stored
              .toBuilder()
              .clearNotification()
              .addAllNotification(stored.notificationList.filter { it.id !in expiredIds })
              .build()
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Failed to reschedule notifications", e)
      }
    }
  }

  /** Removes a notification from the schedule and cancels the alarm for the notification. */
  fun removeNotification(id: String) {
    ensureLoaded()
    val removed = _scheduledNotifications.value.find { it.id == id }
    removed?.let {
      val pendingIntent =
        NotificationPendingIntentHelper.buildNotificationPendingIntent(
          context,
          it.id,
          it.title,
          it.message,
          it.deeplink,
          it.repeatDaily,
          it.hour,
          it.minute,
          it.channelId,
          it.channelName,
        )
      val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
      alarmManager.cancel(pendingIntent)
    }
    _scheduledNotifications.update { list -> list.filter { it.id != id } }
    saveNotifications()
  }
}

object ScheduledNotificationsSerializer : Serializer<ScheduledNotifications> {
  override val defaultValue: ScheduledNotifications = ScheduledNotifications.getDefaultInstance()

  override suspend fun readFrom(input: InputStream): ScheduledNotifications {
    try {
      return ScheduledNotifications.parseFrom(input)
    } catch (exception: InvalidProtocolBufferException) {
      throw CorruptionException("Cannot read proto.", exception)
    }
  }

  override suspend fun writeTo(t: ScheduledNotifications, output: OutputStream) = t.writeTo(output)
}

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface NotificationScheduleManagerEntryPoint {
  fun notificationScheduleManager(): NotificationScheduleManager
}

