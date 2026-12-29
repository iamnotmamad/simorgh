package com.simorgh.ui.common

import android.Manifest
import android.content.ClipData
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush.Companion.linearGradient
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.ln
import kotlin.math.pow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val TAG = "AGUtils"

val SMALL_BUTTON_CONTENT_PADDING =
  PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp)

/** Format the bytes into a human-readable format. */
fun Long.humanReadableSize(si: Boolean = true, extraDecimalForGbAndAbove: Boolean = false): String {
  val bytes = this

  val unit = if (si) 1000 else 1024
  if (bytes < unit) return "$bytes B"
  val exp = (ln(bytes.toDouble()) / ln(unit.toDouble())).toInt()
  val pre = (if (si) "kMGTPE" else "KMGTPE")[exp - 1] + if (si) "" else "i"
  var formatString = "%.1f %sB"
  if (extraDecimalForGbAndAbove && pre.lowercase() != "k" && pre != "M") {
    formatString = "%.2f %sB"
  }
  return String.format(Locale.US, formatString, bytes / unit.toDouble().pow(exp.toDouble()), pre)
}

fun Float.humanReadableDuration(): String {
  val milliseconds = this
  if (milliseconds < 1000) {
    return String.format(Locale.US, "%d ms", milliseconds.toInt())
  }
  val seconds = milliseconds / 1000f
  if (seconds < 60) {
    return String.format(Locale.US, "%.1f s", seconds)
  }

  val minutes = seconds / 60f
  if (minutes < 60) {
    return String.format(Locale.US, "%.1f min", minutes)
  }

  val hours = minutes / 60f
  return String.format(Locale.US, "%.1f h", hours)
}

fun Long.formatToHourMinSecond(): String {
  val ms = this
  if (ms < 0) {
    return "-"
  }

  val seconds = ms / 1000
  val hours = seconds / 3600
  val minutes = (seconds % 3600) / 60
  val remainingSeconds = seconds % 60

  val parts = mutableListOf<String>()

  if (hours > 0) {
    parts.add("$hours h")
  }
  if (minutes > 0) {
    parts.add("$minutes min")
  }
  if (remainingSeconds > 0 || (hours == 0L && minutes == 0L)) {
    parts.add("$remainingSeconds sec")
  }

  return parts.joinToString(" ")
}

fun getDistinctiveColor(index: Int): Color {
  val colors =
    listOf(
      //      Color(0xffe6194b),
      Color(0xff3cb44b),
      Color(0xffffe119),
      Color(0xff4363d8),
      Color(0xfff58231),
      Color(0xff911eb4),
      Color(0xff46f0f0),
      Color(0xfff032e6),
      Color(0xffbcf60c),
      Color(0xfffabebe),
      Color(0xff008080),
      Color(0xffe6beff),
      Color(0xff9a6324),
      Color(0xfffffac8),
      Color(0xff800000),
      Color(0xffaaffc3),
      Color(0xff808000),
      Color(0xffffd8b1),
      Color(0xff000075),
    )
  return colors[Math.floorMod(index, colors.size)]
}

fun Context.createTempPictureUri(
  fileName: String = "picture_${System.currentTimeMillis()}",
  fileExtension: String = ".png",
): Uri {
  val tempFile = File.createTempFile(fileName, fileExtension, cacheDir).apply { createNewFile() }

  return FileProvider.getUriForFile(
    applicationContext,
    "com.simorgh.provider" /* {applicationId}.provider */,
    tempFile,
  )
}

fun checkNotificationPermissionAndStartDownload(
  context: Context,
  launcher: ManagedActivityResultLauncher<String, Boolean>,
  modelManagerViewModel: ModelManagerViewModel,
  task: Task?,
  model: Model,
) {
  // Check permission
  when (PackageManager.PERMISSION_GRANTED) {
    // Already got permission. Call the lambda.
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) -> {
      modelManagerViewModel.downloadModel(task = task, model = model)
    }

    // Otherwise, ask for permission
    else -> {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
      } else {
        // POST_NOTIFICATIONS does not exist before Android 13, so
        // checkSelfPermission always reports it as denied there and the
        // download would never start on Android 9-12. No permission is
        // needed on those versions; start the download directly.
        modelManagerViewModel.downloadModel(task = task, model = model)
      }
    }
  }
}

fun ensureValidFileName(fileName: String): String {
  // Keep Unicode letters/digits so Persian model file names survive instead of all
  // collapsing to the same "____.task" (which made distinct imports overwrite each
  // other). Everything else, including path separators, becomes "_".
  var sanitized = fileName.trim().replace(Regex("[^\\p{L}\\p{N}._-]"), "_")
  // A name of only dots ("." / "..") or an empty name (provider gave no display
  // name, URL ended in "/") would point at the imports directory itself and crash
  // the import when opening the output stream. Leading dots also hide the file.
  sanitized = sanitized.trimStart('.')
  if (sanitized.isEmpty()) {
    return "imported_model"
  }
  // Cap the length (preserving the extension) so a very long display name does not
  // fail with ENAMETOOLONG on the 255-byte filesystem limit. The cap is in UTF-8
  // bytes, not chars: 120 Persian chars are ~240 bytes and 120 CJK chars ~360,
  // and the import first writes "<name>.<uuid>.tmp" (+41 bytes), so a char cap
  // still let long non-ASCII names fail the import. 180 bytes leaves room for
  // that temporary suffix.
  val maxBytes = 180
  if (sanitized.toByteArray(Charsets.UTF_8).size > maxBytes) {
    val extension = sanitized.substringAfterLast('.', "")
    val suffix =
      if (extension.isNotEmpty() && extension.length <= 16) ".$extension" else ""
    val base = if (suffix.isEmpty()) sanitized else sanitized.dropLast(suffix.length)
    var budget = maxBytes - suffix.toByteArray(Charsets.UTF_8).size
    val truncated = StringBuilder()
    var i = 0
    while (i < base.length) {
      val codePoint = Character.codePointAt(base, i)
      val charCount = Character.charCount(codePoint)
      val charBytes =
        base.substring(i, i + charCount).toByteArray(Charsets.UTF_8).size
      if (charBytes > budget) break
      truncated.append(base, i, i + charCount)
      budget -= charBytes
      i += charCount
    }
    sanitized = truncated.toString() + suffix
  }
  return sanitized
}

@Composable
fun getCartoonOutlineColor(): Color {
  val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
  return if (isDark) Color(0xFF888888).copy(alpha = 0.6f) else Color(0xFF2D2D2D).copy(alpha = 0.4f)
}

/**
 * A composable that animates text appearing to "swipe" into view from left to right.
 *
 * This effect is created by animating a linear gradient brush that colors the text, combined with
 * an alpha animation for fading. The text gradually becomes visible as the gradient moves across
 * it, revealing the full text by the end of the animation.
 */
@Composable
fun SwipingText(
  text: String,
  style: TextStyle,
  color: Color,
  modifier: Modifier = Modifier,
  animationDelay: Long = 0,
  animationDurationMs: Int = 300,
  edgeGradientRelativeSize: Float = 1.0f,
) {
  val progress =
    rememberDelayedAnimationProgress(
      initialDelay = animationDelay,
      animationDurationMs = animationDurationMs,
      animationLabel = "swiping text",
      easing = LinearEasing,
    )
  Text(
    text,
    style =
      style.copy(
        brush =
          linearGradient(
            colorStops =
              arrayOf(
                (1f + edgeGradientRelativeSize) * progress - edgeGradientRelativeSize to color,
                (1f + edgeGradientRelativeSize) * progress to Color.Transparent,
              )
          )
      ),
    modifier = modifier.graphicsLayer { alpha = progress },
  )
}

/**
 * A composable that animates the revelation of text using a linear gradient mask.
 *
 * The text appears to "wipe" into view from left to right, controlled by an animation progress.
 * This is achieved by drawing a gradient mask over the text that moves horizontally, revealing the
 * content as the animation progresses.
 *
 * The core of the revelation effect relies on `BlendMode.DstOut`. First, the text content
 * (`drawContent()`) is rendered as the "destination." Then, a rectangle filled with a `maskBrush`
 * (our linear gradient) is drawn as the "source." `DstOut` works by taking the destination (the
 * text) and making transparent any parts that overlap with the opaque (non-transparent) regions of
 * the source (the red part of our mask). As the `maskBrush` animates and slides across the text,
 * the transparent portion of the mask "reveals" the text, creating the wipe-in effect.
 */
@Composable
fun RevealingText(
  text: String,
  style: TextStyle,
  modifier: Modifier = Modifier,
  annotatedText: AnnotatedString? = null,
  animationDelay: Long = 0,
  animationDurationMs: Int = 300,
  edgeGradientRelativeSize: Float = 0.5f,
  extraTextPadding: Dp = 16.dp,
) {
  val progress =
    rememberDelayedAnimationProgress(
      initialDelay = animationDelay,
      animationDurationMs = animationDurationMs,
      animationLabel = "revealing text",
    )
  val maskBrush =
    linearGradient(
      colorStops =
        arrayOf(
          (1f + edgeGradientRelativeSize) * progress - edgeGradientRelativeSize to
            Color.Transparent,
          (1f + edgeGradientRelativeSize) * progress to Color.Red,
        )
    )
  Box(
    modifier =
      modifier
        .graphicsLayer(alpha = 0.99f, compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
          drawContent()
          drawRect(brush = maskBrush, blendMode = BlendMode.DstOut)
        },
    contentAlignment = Alignment.Center,
  ) {
    if (annotatedText != null) {
      Text(annotatedText, style = style, modifier = Modifier.padding(horizontal = extraTextPadding))
    } else {
      Text(text, style = style, modifier = Modifier.padding(horizontal = extraTextPadding))
    }
  }
}

/** Another version of RevealingText with animationProgress passed in. */
@Composable
fun RevealingText(
  text: String,
  style: TextStyle,
  animationProgress: Float,
  modifier: Modifier = Modifier,
  textAlign: TextAlign? = null,
  edgeGradientRelativeSize: Float = 0.5f,
) {
  val maskBrush =
    linearGradient(
      colorStops =
        arrayOf(
          (1f + edgeGradientRelativeSize) * animationProgress - edgeGradientRelativeSize to
            Color.Transparent,
          (1f + edgeGradientRelativeSize) * animationProgress to Color.Red,
        )
    )
  Box(
    modifier =
      modifier
        .graphicsLayer(alpha = 0.99f, compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
          drawContent()
          drawRect(brush = maskBrush, blendMode = BlendMode.DstOut)
        },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text,
      style = style,
      modifier = modifier.padding(horizontal = 16.dp),
      textAlign = textAlign,
    )
  }
}

/**
 * A reusable Composable function that provides an animated float progress value after an initial
 * delay.
 *
 * This function is ideal for creating "enter" animations that start after a specified pause,
 * allowing for staggered or timed visual effects. It uses `animateFloatAsState` to smoothly
 * transition the progress from 0f to 1f.
 */
@Composable
fun rememberDelayedAnimationProgress(
  initialDelay: Long = 0,
  animationDurationMs: Int,
  animationLabel: String,
  easing: Easing = FastOutSlowInEasing,
): Float {
  var startAnimation by remember { mutableStateOf(false) }
  val progress: Float by
    animateFloatAsState(
      if (startAnimation) 1f else 0f,
      label = animationLabel,
      animationSpec = tween(durationMillis = animationDurationMs, easing = easing),
    )
  LaunchedEffect(Unit) {
    delay(initialDelay)
    startAnimation = true
  }
  return progress
}

// Share/copy used one fixed cache file ("shared_image.png" /
// "copied_image.png"): the receiving app and the clipboard read the URI
// lazily, so sharing or copying a second image overwrote the first one's
// file and the earlier target pasted/received the wrong picture. Give
// every share/copy its own file, and prune day-old leftovers so the cache
// does not grow without bound.
private fun uniqueImageCacheFile(cachePath: File, fileName: String): File {
  val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
  cachePath.listFiles()?.forEach { file ->
    if (file.isFile && file.lastModified() < cutoff) {
      file.delete()
    }
  }
  val dotIndex = fileName.lastIndexOf('.')
  val uniqueName =
    if (dotIndex > 0) {
      fileName.substring(0, dotIndex) + "_" + UUID.randomUUID() + fileName.substring(dotIndex)
    } else {
      fileName + "_" + UUID.randomUUID()
    }
  return File(cachePath, uniqueName)
}

suspend fun Context.shareBitmap(
  bitmap: Bitmap,
  fileName: String = "shared_image.png",
  dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  withContext(dispatcher) {
    try {
      val cachePath = File(cacheDir, "images")
      cachePath.mkdirs()
      val tempFile = uniqueImageCacheFile(cachePath, fileName)
      FileOutputStream(tempFile).use { outputStream ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
      }
      val contentUri =
        FileProvider.getUriForFile(this@shareBitmap, "$packageName.provider", tempFile)
      val shareIntent =
        Intent().apply {
          action = Intent.ACTION_SEND
          putExtra(Intent.EXTRA_STREAM, contentUri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          type = "image/png"
          clipData = ClipData.newRawUri("", contentUri)
        }
      startActivity(Intent.createChooser(shareIntent, "Share Image"))
    } catch (e: Exception) {
      Log.e(TAG, "Failed to share bitmap", e)
    }
  }
}

suspend fun Context.copyBitmapToClipboard(
  bitmap: Bitmap,
  fileName: String = "copied_image.png",
  dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Boolean {
  // Callers showed "copied" unconditionally while every failure was
  // swallowed here; report the real outcome instead.
  return withContext(dispatcher) {
    try {
      val cachePath = File(cacheDir, "images")
      cachePath.mkdirs()
      val tempFile = uniqueImageCacheFile(cachePath, fileName)
      val compressed =
        FileOutputStream(tempFile).use { outputStream ->
          bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        }
      if (!compressed) return@withContext false
      val contentUri =
        FileProvider.getUriForFile(this@copyBitmapToClipboard, "$packageName.provider", tempFile)
      val clipboard =
        getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
      val clip = ClipData.newUri(contentResolver, "Image", contentUri)
      clipboard.setPrimaryClip(clip)
      true
    } catch (e: Exception) {
      Log.e(TAG, "Failed to copy bitmap to clipboard", e)
      false
    }
  }
}

suspend fun Context.saveBitmapToMediaStore(
  bitmap: Bitmap,
  fileName: String,
  dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Boolean {
  return withContext(dispatcher) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      // minSdk is 28 and the app holds no WRITE_EXTERNAL_STORAGE permission,
      // so a MediaStore insert always failed on Android 9 and saving a chat
      // image silently did nothing. The app-specific Pictures directory
      // needs no permission; scanning it makes the image show in galleries.
      return@withContext try {
        val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return@withContext false
        dir.mkdirs()
        val file = File(dir, fileName)
        val success =
          FileOutputStream(file).use { outputStream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
          }
        if (success) {
          MediaScannerConnection.scanFile(this@saveBitmapToMediaStore, arrayOf(file.absolutePath), arrayOf("image/png"), null)
        } else {
          file.delete()
        }
        success
      } catch (e: Exception) {
        Log.e(TAG, "Failed to save bitmap on Android 9", e)
        false
      }
    }
    val resolver: ContentResolver = contentResolver
    val imageCollection: Uri =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
      } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
      }

    val contentValues =
      ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
        put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
      }

    var imageUri: Uri? = null
    try {
      imageUri = resolver.insert(imageCollection, contentValues) ?: return@withContext false
      val success =
        resolver.openOutputStream(imageUri)?.use { outputStream ->
          bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
        } ?: false

      if (!success) {
        resolver.delete(imageUri, null, null)
      }
      success
    } catch (e: Exception) {
      Log.e(TAG, "Failed to save bitmap to MediaStore", e)
      imageUri?.let { resolver.delete(it, null, null) }
      false
    }
  }
}
