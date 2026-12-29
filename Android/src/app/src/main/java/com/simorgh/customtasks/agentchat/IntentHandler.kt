package com.simorgh.customtasks.agentchat

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.util.Log
import androidx.core.content.ContextCompat.checkSelfPermission
import androidx.core.net.toUri
import com.simorgh.notifications.NotificationScheduleManagerEntryPoint
import com.simorgh.proto.ScheduledNotification
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import dagger.hilt.android.EntryPointAccessors
import java.lang.Exception
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@JsonClass(generateAdapter = true)
data class SendEmailParams(
  val extra_email: String,
  val extra_subject: String,
  val extra_text: String,
)

@JsonClass(generateAdapter = true)
data class SendSmsParams(val phone_number: String, val sms_body: String)

@JsonClass(generateAdapter = true)
data class CreateCalendarEventParams(
  val title: String,
  val description: String,
  val begin_time: String,
  val end_time: String,
)

@JsonClass(generateAdapter = true) data class ReadCalendarEventsParams(val date: String)

@JsonClass(generateAdapter = true)
data class CalendarEventDto(
  val title: String,
  val description: String,
  val begin_time: String,
  val end_time: String,
)

@JsonClass(generateAdapter = true)
data class ReadCalendarEventsResponse(val events: List<CalendarEventDto>)

enum class IntentAction(val action: String) {
  SEND_EMAIL("send_email"),
  SEND_SMS("send_sms"),
  CREATE_CALENDAR_EVENT("create_calendar_event"),
  READ_CALENDAR_EVENTS("read_calendar_events"),
  GET_CURRENT_DATE_AND_TIME("get_current_date_and_time"),
  SCHEDULE_NOTIFICATION("schedule_notification");

  companion object {
    fun from(action: String): IntentAction? = entries.find { it.action == action }
  }
}

@JsonClass(generateAdapter = true)
data class ScheduleNotificationParams(
  val title: String,
  val message: String,
  val hour: Int,
  val minute: Int,
  val deeplink: String? = null,
  val task_id: String? = null,
  val model_name: String? = null,
  val year: Int? = null,
  val month: Int? = null,
  val day: Int? = null,
  val repeat_daily: Boolean? = null,
)

object IntentHandler {
  private const val TAG = "IntentHandler"

  suspend fun handleAction(
    context: Context,
    action: String,
    parameters: String,
    // requestPermission is a suspend function that takes a permission string and returns true if
    // the permission is granted, false otherwise.
    requestPermission: suspend (String) -> Boolean,
  ): String {
    return when (IntentAction.from(action)) {
      IntentAction.SEND_EMAIL -> {
        try {
          val moshi = Moshi.Builder().build()
          val jsonAdapter = moshi.adapter(SendEmailParams::class.java)
          val params = jsonAdapter.fromJson(parameters)
          val email = params?.extra_email?.let { normalizeEmailRecipient(it) }
          if (params != null && email != null) {
            // ACTION_SENDTO + a mailto: URI restricts the chooser to mail apps. The old
            // ACTION_SEND code set data and then type, and Intent.setType() clears the data,
            // so every share target was offered instead of just mail apps.
            val intent =
              Intent(
                  Intent.ACTION_SENDTO,
                  android.net.Uri.fromParts("mailto", email, null),
                )
                .apply {
                  putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                  putExtra(Intent.EXTRA_SUBJECT, params.extra_subject)
                  putExtra(Intent.EXTRA_TEXT, params.extra_text)
                }
            context.startActivity(intent)
            "succeeded"
          } else {
            Log.e(TAG, "Failed to parse send_email parameters: $parameters")
            "failed"
          }
        } catch (e: Exception) {
          Log.e(TAG, "Failed to parse send_email parameters: $parameters", e)
          "failed"
        }
      }
      IntentAction.SEND_SMS -> {
        try {
          val moshi = Moshi.Builder().build()
          val jsonAdapter = moshi.adapter(SendSmsParams::class.java)
          val params = jsonAdapter.fromJson(parameters)
          val phoneNumber = params?.phone_number?.let { normalizePhoneRecipient(it) }
          if (params != null && phoneNumber != null) {
            // fromParts encodes the number; interpolating it raw let characters such as
            // '#', '?' or spaces in model output truncate or corrupt the recipient.
            val uri = android.net.Uri.fromParts("smsto", phoneNumber, null)
            val intent = Intent(Intent.ACTION_SENDTO, uri)
            intent.putExtra("sms_body", params.sms_body)
            context.startActivity(intent)
            "succeeded"
          } else {
            Log.e(TAG, "Failed to parse send_sms parameters: $parameters")
            "failed"
          }
        } catch (e: Exception) {
          Log.e(TAG, "Failed to parse send_sms parameters: $parameters", e)
          "failed"
        }
      }
      IntentAction.CREATE_CALENDAR_EVENT -> {
        try {
          val moshi = Moshi.Builder().build()
          val jsonAdapter = moshi.adapter(CreateCalendarEventParams::class.java)
          val params = jsonAdapter.fromJson(parameters)
          val beginTimeMillis =
            params?.let { parseStrictDate(it.begin_time, "yyyy-MM-dd'T'HH:mm:ss")?.time }
          val endTimeMillis =
            params?.let { parseStrictDate(it.end_time, "yyyy-MM-dd'T'HH:mm:ss")?.time }
          if (params != null && beginTimeMillis != null && endTimeMillis != null &&
              endTimeMillis > beginTimeMillis) {
            val intent =
              Intent(Intent.ACTION_INSERT).apply {
                data = Events.CONTENT_URI
                putExtra(Events.TITLE, params.title)
                putExtra(Events.DESCRIPTION, params.description)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginTimeMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endTimeMillis)
              }
            context.startActivity(intent)
            "succeeded"
          } else {
            Log.e(TAG, "Failed to parse create_calendar_event parameters: $parameters")
            "failed"
          }
        } catch (e: Exception) {
          Log.e(TAG, "Failed to parse create_calendar_event parameters: $parameters", e)
          "failed"
        }
      }
      IntentAction.READ_CALENDAR_EVENTS -> {
        readCalendarEvents(context, parameters, requestPermission)
      }
      IntentAction.GET_CURRENT_DATE_AND_TIME -> {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss EEEE", Locale.getDefault())
        val currentDateAndTime = sdf.format(Date())
        Log.d(
          TAG,
          "get_current_date_and_time via handleAction. Current date and time: $currentDateAndTime",
        )
        currentDateAndTime
      }
      IntentAction.SCHEDULE_NOTIFICATION -> {
        scheduleNotification(context, parameters, requestPermission)
      }
      null -> "failed"
    }
  }


  /**
   * Returns the trimmed recipient if it is a plausible single email address, else null.
   *
   * Only blank was rejected before, so a hallucinated recipient with no "@" (a person's
   * name, "the manager") or with internal spaces opened the mail app addressed to
   * nobody while the tool reported "succeeded" and the model told the user the email
   * was on its way. Rejecting it here returns "failed", which the model can retry on.
   * The check stays permissive about the character set (internationalized addresses
   * pass); it only requires one "@", non-empty local/domain parts, no whitespace or
   * angle brackets, and a dotted domain with non-empty labels.
   */
  private fun normalizeEmailRecipient(raw: String): String? {
    val email = raw.trim()
    if (email.isEmpty() || email.any { it.isWhitespace() || it == '<' || it == '>' }) {
      return null
    }
    val parts = email.split("@")
    if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) return null
    val domainLabels = parts[1].split(".")
    if (domainLabels.size < 2 || domainLabels.any { it.isEmpty() }) return null
    return email
  }

  /**
   * Returns the recipient as ASCII digits (with an optional leading "+"), else null.
   *
   * The model copies the number the way the user wrote it, which for a Persian user is
   * routinely Persian digits ("۰۹۱۲...") plus grouping spaces/dashes. Those were put
   * into the smsto: URI as-is: the SMS app opened with an unusable recipient while the
   * tool reported "succeeded". Convert Persian/Arabic digits, drop grouping
   * punctuation, and reject anything that is not 3-15 digits (short codes to E.164),
   * so a name or other hallucinated text fails here instead of in the SMS app.
   */
  private fun normalizePhoneRecipient(raw: String): String? {
    val ascii =
      raw.trim().map { ch ->
        when (ch) {
          in '۰'..'۹' -> '0' + (ch - '۰')
          in '٠'..'٩' -> '0' + (ch - '٠')
          else -> ch
        }
      }
    val compact = ascii.filter { it !in listOf(' ', '-', '(', ')', '.') }.joinToString("")
    val digits = compact.removePrefix("+")
    if (digits.length !in 3..15 || !digits.all { it.isDigit() }) return null
    return compact
  }

  suspend fun readCalendarEvents(
    context: Context,
    parameters: String,
    requestPermission: suspend (String) -> Boolean,
  ): String {
    if (
      checkSelfPermission(context, android.Manifest.permission.READ_CALENDAR) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
      val granted = requestPermission(android.Manifest.permission.READ_CALENDAR)
      if (!granted) {
        Log.e(TAG, "READ_CALENDAR permission denied by user")
        return "failed: READ_CALENDAR permission denied by user"
      }
    }

    try {
      val moshi = Moshi.Builder().build()
      val jsonAdapter = moshi.adapter(ReadCalendarEventsParams::class.java)
      val params = jsonAdapter.fromJson(parameters)
      if (params != null) {
        val dateObj = parseStrictDate(params.date, "yyyy-MM-dd")
        if (dateObj != null) {
          val cal =
            Calendar.getInstance().apply {
              timeInMillis = dateObj.time
              set(Calendar.HOUR_OF_DAY, 0)
              set(Calendar.MINUTE, 0)
              set(Calendar.SECOND, 0)
              set(Calendar.MILLISECOND, 0)
            }
          val startOfDayMillis = cal.timeInMillis

          cal.apply {
            add(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MILLISECOND, -1)
          }
          val endOfDayMillis = cal.timeInMillis

          val projection =
            arrayOf(
              Instances.TITLE,
              Instances.DESCRIPTION,
              Instances.BEGIN,
              Instances.END,
              Instances.ALL_DAY,
            )

          val builder = Instances.CONTENT_URI.buildUpon()
          android.content.ContentUris.appendId(builder, startOfDayMillis)
          android.content.ContentUris.appendId(builder, endOfDayMillis)

          val cursor =
            context.contentResolver.query(
              builder.build(),
              projection,
              null,
              null,
              "${Instances.BEGIN} ASC",
            )

          // ContentResolver.query can return a null cursor (e.g. the calendar
          // provider is unavailable). Falling through with an empty list
          // reported "no events that day" as a successful read, so the model
          // told the user their day was free when nothing was actually read.
          if (cursor == null) {
            Log.e(TAG, "Calendar provider returned a null cursor")
            return "failed: calendar provider unavailable"
          }

          val eventsList = mutableListOf<CalendarEventDto>()
          cursor.use { c ->
            val titleIdx = c.getColumnIndex(Instances.TITLE)
            val descIdx = c.getColumnIndex(Instances.DESCRIPTION)
            val startIdx = c.getColumnIndex(Instances.BEGIN)
            val endIdx = c.getColumnIndex(Instances.END)
            val allDayIdx = c.getColumnIndex(Instances.ALL_DAY)
            // Machine-readable output for the model: keep ASCII digits regardless of the
            // device locale (e.g. fa would otherwise emit Persian digits).
            val timeFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            // All-day events are stored as UTC midnights. Formatting them in
            // the local timezone shifted them (03:30 in Tehran, the previous
            // evening west of UTC), so the model reported the wrong time --
            // or the wrong day -- for every all-day event.
            val utcTimeFormat =
              SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
              }
            while (c.moveToNext()) {
              val title = if (titleIdx >= 0) c.getString(titleIdx) ?: "" else ""
              val desc = if (descIdx >= 0) c.getString(descIdx) ?: "" else ""
              val start = if (startIdx >= 0) c.getLong(startIdx) else 0L
              val end = if (endIdx >= 0) c.getLong(endIdx) else 0L
              val format =
                if (allDayIdx >= 0 && c.getInt(allDayIdx) != 0) utcTimeFormat else timeFormat
              eventsList.add(
                CalendarEventDto(
                  title = title,
                  description = desc,
                  begin_time = if (start > 0) format.format(Date(start)) else "",
                  end_time = if (end > 0) format.format(Date(end)) else "",
                )
              )
            }
          }
          val responseAdapter = moshi.adapter(ReadCalendarEventsResponse::class.java)
          return responseAdapter.toJson(ReadCalendarEventsResponse(eventsList))
        } else {
          Log.e(TAG, "Failed to parse read_calendar_events date: ${params.date}")
          return "failed"
        }
      } else {
        Log.e(TAG, "Failed to parse read_calendar_events parameters: $parameters")
        return "failed"
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to read calendar events: $parameters", e)
      return "failed: ${e.message}"
    }
  }

  /**
   * Parses [value] strictly against [pattern], returning null on any mismatch.
   *
   * SimpleDateFormat is lenient by default: "2026-02-31" silently rolls over to March 3 and
   * trailing garbage after a valid prefix is ignored, so a hallucinated date from the model
   * created/read an event on the wrong day while reporting success. Locale.US also pins ASCII
   * digits for the ISO-style input the model produces.
   */
  internal fun parseStrictDate(value: String, pattern: String): Date? {
    val format = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
    val position = ParsePosition(0)
    val parsed = format.parse(value, position) ?: return null
    return if (position.index == value.length) parsed else null
  }

  suspend fun scheduleNotification(
    context: Context,
    parameters: String,
    requestPermission: suspend (String) -> Boolean,
  ): String {
    try {
      // On Android 13+ a reminder scheduled without POST_NOTIFICATIONS
      // "succeeds" and the alarm fires, but NotificationManager.notify is a
      // silent no-op and the one-shot is then deleted -- the user is told
      // the reminder is set and it never appears. Ask through the same
      // permission flow read_calendar_events uses, and fail (so the model
      // can tell the user) instead of scheduling into the void.
      if (
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
          checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
      ) {
        val granted = requestPermission(android.Manifest.permission.POST_NOTIFICATIONS)
        if (!granted) {
          Log.e(TAG, "POST_NOTIFICATIONS permission denied by user")
          return "failed: POST_NOTIFICATIONS permission denied by user"
        }
      }
      val moshi = Moshi.Builder().build()
      val jsonAdapter = moshi.adapter(ScheduleNotificationParams::class.java)
      val params = jsonAdapter.fromJson(parameters)
      if (params != null) {
        // A blank title/message schedules "successfully" and later fires an
        // empty notification (the receiver fallbacks only cover missing
        // extras, not blank ones), with no error for the model to retry on.
        // Reject it like the invalid deeplink below, and store the trimmed
        // text so padded values do not show with leading/trailing spaces.
        val title = params.title.trim()
        val message = params.message.trim()
        if (title.isEmpty() || message.isEmpty()) {
          Log.e(TAG, "Invalid schedule_notification blank title/message")
          return "failed"
        }
        val notificationProtoBuilder =
          ScheduledNotification.newBuilder()
            .setId(java.util.UUID.randomUUID().toString())
            .setTitle(title)
            .setMessage(message)
            .setHour(params.hour)
            .setMinute(params.minute)
            .setChannelId("agent_skill_tasks_channel")
            .setChannelName("Agent Skill Task")
        // The tap intent is scoped to this package and the manifest only
        // registers the simorgh scheme, so a model-supplied deeplink with any
        // other scheme schedules "successfully" but tapping the notification
        // goes nowhere. Reject it so the model can retry with a real
        // simorgh:// link. A host-less link ("simorgh://?query=...",
        // "simorgh:///llm_agent_chat", "simorgh://#frag") passes the length
        // check but the nav graph keys routing off the host, so the tap
        // still goes nowhere. A blank deeplink is different: like blank
        // task_id/model_name below, the model emits "" for an omitted
        // optional field, so count it as absent and build the fallback
        // link instead of failing the whole reminder. Surrounding
        // whitespace is trimmed for the same reason.
        val deeplink = params.deeplink?.trim()?.takeIf { it.isNotEmpty() }
        if (
          deeplink != null &&
            (!deeplink.startsWith("simorgh://") ||
              deeplink.length <= "simorgh://".length ||
              deeplink.any { it.isWhitespace() } ||
              android.net.Uri.parse(deeplink).host.isNullOrEmpty())
        ) {
          Log.e(TAG, "Invalid schedule_notification deeplink: ${params.deeplink}")
          return "failed"
        }
        // Blank task_id/model_name count as absent: the model emits "" for
        // omitted fields, and authority("") built a simorgh:// link with no
        // host that tapping the notification could not navigate anywhere.
        if (deeplink != null) {
          notificationProtoBuilder.setDeeplink(deeplink)
        } else if (!params.task_id.isNullOrBlank() && !params.model_name.isNullOrBlank()) {
          val uri =
            android.net.Uri.Builder()
              .scheme("simorgh")
              .authority("model")
              .appendPath(params.task_id.trim())
              .appendPath(params.model_name.trim())
              .appendQueryParameter("query", message)
              .build()
              .toString()
          Log.d(TAG, "Setting constructed deeplink to: $uri")
          notificationProtoBuilder.setDeeplink(uri)
        } else if (!params.task_id.isNullOrBlank()) {
          val uri =
            android.net.Uri.Builder()
              .scheme("simorgh")
              .authority(params.task_id.trim())
              .appendQueryParameter("query", message)
              .build()
              .toString()
          Log.d(TAG, "Setting constructed deeplink to: $uri")
          notificationProtoBuilder.setDeeplink(uri)
        } else {
          val fallbackUri =
            android.net.Uri.Builder()
              .scheme("simorgh")
              .authority("llm_agent_chat")
              .appendQueryParameter("query", message)
              .build()
              .toString()
          Log.d(TAG, "Setting fallback deeplink to: $fallbackUri")
          notificationProtoBuilder.setDeeplink(fallbackUri)
        }
        if (params.year != null) {
          notificationProtoBuilder.setYear(params.year)
        }
        if (params.month != null) {
          notificationProtoBuilder.setMonth(params.month)
        }
        if (params.day != null) {
          notificationProtoBuilder.setDay(params.day)
        }
        if (params.repeat_daily != null) {
          notificationProtoBuilder.setRepeatDaily(params.repeat_daily)
        }

        val entryPoint =
          EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationScheduleManagerEntryPoint::class.java,
          )
        val success =
          entryPoint
            .notificationScheduleManager()
            .scheduleNotification(notificationProtoBuilder.build())
        if (!success) {
          return "failed"
        }
        return "succeeded"
      } else {
        Log.e(TAG, "Failed to parse schedule_notification parameters: $parameters")
        return "failed"
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to parse schedule_notification parameters: $parameters", e)
      return "failed"
    }
  }
}


