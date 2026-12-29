package com.simorgh

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class SimorghFcmMessagingService : FirebaseMessagingService() {
  override fun onMessageReceived(remoteMessage: RemoteMessage) {
    // TODO(developer): Handle FCM messages here.
    // Not getting messages here? See why this may be: https://goo.gl/39bRNJ
    Log.d(TAG, "Full message: $remoteMessage")
    Log.d(TAG, "From: ${remoteMessage.from}")

    // Combine data and notification payloads
    val data = remoteMessage.data
    val notification = remoteMessage.notification

    val deeplink = data["deeplink"]
    val imageUrlStr = data["image_url"]
    val imageUrl = imageUrlStr?.let { it.toUri() }

    // Prefer data title/body, fallback to notification. A blank data value
    // must not override a real notification title/body: the payload often
    // carries empty strings for unset fields, and the old null-only
    // fallback then posted a notification with an empty title/body (or an
    // entirely blank one) instead of the text that was actually sent.
    val title = data["title"]?.trim()?.takeIf { it.isNotEmpty() }
      ?: notification?.title?.trim()?.takeIf { it.isNotEmpty() }
    val body = data["body"]?.trim()?.takeIf { it.isNotEmpty() }
      ?: notification?.body?.trim()?.takeIf { it.isNotEmpty() }

    Log.d(TAG, "Extracted FCM Data -> Title: $title, Body: $body, Deeplink: $deeplink")

    // Either field alone is a real push: a title-only announcement or a
    // body-only message used to fall into handleNow() and vanish, even
    // though sendNotification already falls back to the app news title
    // when the title is missing.
    if (title != null || body != null) {
      sendNotification(title, body ?: "", imageUrl, deeplink)
    } else if (data.isNotEmpty()) {
      handleNow()
    }

    // Also if you intend on generating your own notificatisons as a result of a received FCM
    // message, here is where that should be initiated. See sendNotification method below.

  }

  private fun handleNow() {
    Log.d(TAG, "Short lived task is done.")
  }

  private fun sendNotification(
    title: String?,
    messageBody: String,
    imageUrl: android.net.Uri?,
    deeplink: String? = null,
  ) {
    // The deeplink comes from the push payload. MainActivity already restricts
    // the FCM "deeplink" extra to http(s) (browser) and simorgh:// (in-app),
    // but this service built an ACTION_VIEW for *any* scheme with no package:
    // a payload with tel:/sms:/file: (or another app's scheme) opened that app
    // on tap, and a simorgh:// link could be intercepted by any app claiming
    // the scheme. Mirror the MainActivity rules here.
    val deeplinkUri = deeplink?.takeIf { it.isNotEmpty() }?.toUri()
    val intent =
      when (deeplinkUri?.scheme?.lowercase()) {
        "simorgh" ->
          Intent(Intent.ACTION_VIEW, deeplinkUri).apply {
            setPackage(packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
          }
        "http", "https" ->
          Intent(Intent.ACTION_VIEW, deeplinkUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
          }
        else -> {
          if (deeplinkUri != null) {
            Log.w(TAG, "Ignoring deeplink with unsupported scheme: $deeplink")
          }
          Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
          }
        }
      }
    // Distinct pushes must not overwrite each other: notification id and
    // PendingIntent request code were both the constant 0, so a second push
    // silently replaced an unread first one. Derive both from the content so
    // re-sending the same push still updates in place.
    val notificationId =
      ("fcm:" + title + "\n" + messageBody + "\n" + deeplink).hashCode() and 0x7fffffff
    val requestCode = notificationId
    val pendingIntent =
      PendingIntent.getActivity(
        this,
        requestCode,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val channelId = "simorgh_high_priority_push_channel"
    val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    val notificationBuilder =
      NotificationCompat.Builder(this, channelId)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title ?: getString(R.string.simorgh_news_notification_title))
        .setContentText(messageBody)
        .setAutoCancel(true)
        .setSound(defaultSoundUri)
        .setContentIntent(pendingIntent)
        .setPriority(NotificationCompat.PRIORITY_HIGH)

    if (imageUrl != null) {
      val bitmap = downloadNotificationBitmap(imageUrl.toString())
      if (bitmap != null) {
        notificationBuilder.setLargeIcon(bitmap)
        notificationBuilder.setStyle(
          NotificationCompat.BigPictureStyle()
            .bigPicture(bitmap)
            .bigLargeIcon(null as android.graphics.Bitmap?)
        )
      }
    }

    val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    // Since android Oreo notification channel is needed.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          channelId,
          getString(R.string.simorgh_news_notification_title),
          NotificationManager.IMPORTANCE_HIGH,
        )
      notificationManager.createNotificationChannel(channel)
    }

    notificationManager.notify(notificationId, notificationBuilder.build())
  }

  /**
   * Downloads the notification image with hard limits. The URL comes from the push payload,
   * and decoding it unbounded (the old code) let a huge or hostile image exhaust memory and
   * crash the FCM service: the full bitmap was decoded at native resolution and the stream
   * was never closed. Cap the download size and downsample to notification size instead.
   */
  private fun downloadNotificationBitmap(urlString: String): android.graphics.Bitmap? {
    var connection: java.net.HttpURLConnection? = null
    return try {
      val url = java.net.URL(urlString)
      if (url.protocol != "https") {
        Log.w(TAG, "Ignoring non-https notification image url")
        return null
      }
      connection = url.openConnection() as java.net.HttpURLConnection
      connection.connectTimeout = 5000
      connection.readTimeout = 5000
      val bytes =
        connection.inputStream.use { input ->
          val output = java.io.ByteArrayOutputStream()
          val buffer = ByteArray(8192)
          var total = 0
          while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_IMAGE_BYTES) {
              Log.w(TAG, "Notification image too large; skipping")
              return null
            }
            output.write(buffer, 0, read)
          }
          output.toByteArray()
        }
      val bounds =
        android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
      android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return null
      }
      var sampleSize = 1
      while (
        bounds.outWidth / sampleSize > MAX_IMAGE_DIMENSION ||
          bounds.outHeight / sampleSize > MAX_IMAGE_DIMENSION
      ) {
        sampleSize *= 2
      }
      val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
      android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    } catch (e: Exception) {
      Log.w(TAG, "Failed to download image", e)
      null
    } finally {
      connection?.disconnect()
    }
  }

  companion object {
    private const val TAG = "AGFcmMessagingService"
    private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    private const val MAX_IMAGE_DIMENSION = 1024
  }
}


