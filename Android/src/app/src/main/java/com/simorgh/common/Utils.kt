package com.simorgh.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.exifinterface.media.ExifInterface
import com.simorgh.SimorghEvent
import com.simorgh.data.SAMPLE_RATE
import com.simorgh.firebaseAnalytics
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "AGUtils"

const val LOCAL_URL_BASE = "https://appassets.androidplatform.net"

fun cleanUpMediapipeTaskErrorMessage(message: String): String {
  var msg = message
  val index = msg.indexOf("=== Source Location Trace")
  if (index >= 0) {
    msg = msg.substring(0, index)
  }
  
  if (msg.contains("too long", ignoreCase = true)) {
    return "متن ورودی بیش از حد طولانی است. لطفاً متن را کوتاه کنید."
  }
  
  return msg
}

fun processLlmResponse(response: String): String {
  return response.replace("\\n", "\n")
}

inline fun <reified T> getJsonResponse(url: String): JsonObjAndTextContent<T>? {
  var connection: HttpURLConnection? = null
  try {
    connection = URL(url).openConnection() as HttpURLConnection
    connection.requestMethod = "GET"
    connection.connectTimeout = 5000 // 5 seconds
    connection.readTimeout = 5000    // 5 seconds
    connection.connect()

    val responseCode = connection.responseCode
    if (responseCode == HttpURLConnection.HTTP_OK) {
      // Bounded read: these endpoints return small JSON documents (skill allowlist,
      // latest-release info). readText() with no cap let a broken or hostile server
      // OOM the app, and Android's transparent gzip decompression means even a small
      // compressed body can expand without limit.
      val maxJsonBytes = 4 * 1024 * 1024
      if (connection.contentLengthLong > maxJsonBytes) {
        Log.e("AGUtils", "JSON response too large: ${connection.contentLengthLong} bytes")
        return null
      }
      val response =
        connection.inputStream.use { stream ->
          val out = java.io.ByteArrayOutputStream()
          val buffer = ByteArray(16 * 1024)
          while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            if (out.size() + read > maxJsonBytes) {
              Log.e("AGUtils", "JSON response exceeded $maxJsonBytes bytes; aborting")
              return null
            }
            out.write(buffer, 0, read)
          }
          out.toString(Charsets.UTF_8.name())
        }

      val jsonObj = parseJson<T>(response)
      return if (jsonObj != null) {
        JsonObjAndTextContent(jsonObj = jsonObj, textContent = response)
      } else {
        null
      }
    } else {
      Log.e("AGUtils", "HTTP error: $responseCode")
    }
  } catch (e: Exception) {
    Log.e("AGUtils", "Error when getting or parsing json response", e)
  } finally {
    connection?.disconnect()
  }

  return null
}

/** Parses a JSON string into an object of type [T] using Gson. */
inline fun <reified T> parseJson(response: String): T? {
  return try {
    val gson = Gson()
    gson.fromJson(response, T::class.java)
  } catch (e: Exception) {
    Log.e("AGUtils", "Error parsing JSON string", e)
    null
  }
}

fun convertWavToMonoWithMaxSeconds(
  context: Context,
  stereoUri: Uri,
  maxSeconds: Int = 30,
): AudioClip? {
  Log.d(TAG, "Start to convert wav file to mono channel")

  try {
    val inputStream =
      (if (stereoUri.scheme == null || stereoUri.scheme == "file") {
        FileInputStream(stereoUri.path ?: "")
      } else {
        context.contentResolver.openInputStream(stereoUri)
      }) ?: return null
    // Bounded read: only the first maxSeconds are ever used, so reading a whole
    // (potentially hundreds of MB) wav into memory first could OOM before the trim.
    // 64 MB covers 30 s even at 192 kHz / 32-bit / stereo with room for metadata
    // chunks; the parser clamps the data chunk to what was actually read.
    val maxWavBytes = 64 * 1024 * 1024
    val originalBytes = inputStream.use { stream ->
      val out = java.io.ByteArrayOutputStream()
      val buffer = ByteArray(64 * 1024)
      while (out.size() < maxWavBytes) {
        val read = stream.read(buffer, 0, minOf(buffer.size, maxWavBytes - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
      }
      out.toByteArray()
    }

    // Walk the RIFF chunks instead of assuming a canonical 44-byte header: files with
    // LIST/fact/bext chunks or a 40-byte extensible fmt chunk used to decode as noise,
    // and non-PCM wav files (float, A-law) were silently treated as 16-bit PCM.
    val wav = parseWavPcm(originalBytes)
    if (wav == null) {
      Log.e(TAG, "Not a supported PCM wav file")
      return null
    }
    Log.d(
      TAG,
      "File metadata: channels: ${wav.channels}, sampleRate: ${wav.sampleRate}, " +
        "bitDepth: ${wav.bitDepth}",
    )

    // Decode only the frames that survive the maxSeconds trim below. Trimming
    // after resampling meant a long 8 kHz (or corrupt low-rate) wav was first
    // upsampled whole -- a 64 MB read could become hundreds of MB of samples
    // and OOM before the trim ever ran.
    val maxInputFrames = maxWavInputFrames(maxSeconds, wav.sampleRate)
    var monoSamples = decodeWavToMono16(originalBytes, wav, maxFrames = maxInputFrames)
    var sampleRate = wav.sampleRate

    // Resample if sample rate is less than 16000 Hz ---
    if (sampleRate < SAMPLE_RATE) {
      Log.d(TAG, "Resampling from $sampleRate Hz to $SAMPLE_RATE Hz.")
      monoSamples = resample(monoSamples, sampleRate, SAMPLE_RATE, channels = 1)
      sampleRate = SAMPLE_RATE
      Log.d(TAG, "Resampling complete. New sample count: ${monoSamples.size}")
    }

    // Trim the audio to maxSeconds ---
    val maxSamples = maxSeconds * sampleRate
    if (monoSamples.size > maxSamples) {
      Log.d(TAG, "Trimming clip from ${monoSamples.size} samples to $maxSamples samples.")
      monoSamples = monoSamples.copyOfRange(0, maxSamples)
    }

    val monoByteBuffer = ByteBuffer.allocate(monoSamples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    monoByteBuffer.asShortBuffer().put(monoSamples)
    return AudioClip(audioData = monoByteBuffer.array(), sampleRate = sampleRate)
  } catch (e: Exception) {
    Log.e(TAG, "Failed to convert wav to mono", e)
    return null
  }
}

internal fun maxWavInputFrames(maxSeconds: Int, sampleRate: Int): Int {
  return (maxSeconds.toLong() * sampleRate).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
}

/** Resamples PCM audio data from an original sample rate to a target sample rate. */
internal fun resample(
  inputSamples: ShortArray,
  originalSampleRate: Int,
  targetSampleRate: Int,
  channels: Int,
): ShortArray {
  if (originalSampleRate == targetSampleRate) {
    return inputSamples
  }

  val ratio = targetSampleRate.toDouble() / originalSampleRate
  // Samples are interleaved by channel; interpolate per channel. The previous
  // implementation only filled the output for mono, so a stereo clip below the
  // target rate (e.g. an 8 kHz stereo wav) came back as pure silence.
  val inputFrames = inputSamples.size / channels
  val outputFrames = (inputFrames * ratio).toInt()
  val resampledData = ShortArray(outputFrames * channels)

  for (frame in 0 until outputFrames) {
    val position = frame / ratio
    val index1 = floor(position).toInt()
    val index2 = index1 + 1
    val fraction = position - index1
    for (channel in 0 until channels) {
      val sample1 =
        if (index1 < inputFrames) inputSamples[index1 * channels + channel].toDouble() else 0.0
      val sample2 =
        if (index2 < inputFrames) inputSamples[index2 * channels + channel].toDouble() else 0.0
      resampledData[frame * channels + channel] =
        (sample1 * (1 - fraction) + sample2 * fraction).toInt().toShort()
    }
  }

  return resampledData
}

fun calculatePeakAmplitude(buffer: ByteArray, bytesRead: Int): Int {
  // Wrap the byte array in a ByteBuffer and set the order to little-endian
  val shortBuffer =
    ByteBuffer.wrap(buffer, 0, bytesRead).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

  var maxAmplitude = 0
  // Iterate through the short buffer to find the maximum absolute value
  while (shortBuffer.hasRemaining()) {
    val currentSample = abs(shortBuffer.get().toInt())
    if (currentSample > maxAmplitude) {
      maxAmplitude = currentSample
    }
  }
  return maxAmplitude
}

fun decodeSampledBitmapFromUri(context: Context, uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
  fun openStream() =
    if (uri.scheme == null || uri.scheme == "file") {
      FileInputStream(uri.path ?: "")
    } else {
      context.contentResolver.openInputStream(uri)
    }

  // First, decode with inJustDecodeBounds=true to check dimensions
  val options =
    BitmapFactory.Options().apply {
      inJustDecodeBounds = true
      openStream()?.use { BitmapFactory.decodeStream(it, null, this) }

      // Calculate inSampleSize
      inSampleSize = calculateInSampleSize(this, reqWidth, reqHeight)

      // Decode bitmap with inSampleSize set
      inJustDecodeBounds = false
    }

  val bitmap = openStream()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null

  // Apply the EXIF orientation here so every caller gets an upright bitmap.
  // Previously only the image picker rotated, and the same photo attached as a
  // file reached the model sideways.
  val orientation =
    try {
      openStream()?.use { stream ->
        ExifInterface(stream)
          .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
      } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (e: Exception) {
      Log.w(TAG, "Failed to read EXIF orientation", e)
      ExifInterface.ORIENTATION_NORMAL
    }
  val rotated = rotateBitmap(bitmap = bitmap, orientation = orientation)
  if (rotated !== bitmap) {
    bitmap.recycle()
  }
  return rotated
}

fun rotateBitmap(bitmap: Bitmap, orientation: Int): Bitmap {
  val matrix = Matrix()
  when (orientation) {
    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1.0f, 1.0f)
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1.0f, -1.0f)
    ExifInterface.ORIENTATION_TRANSPOSE -> {
      matrix.postRotate(90f)
      matrix.preScale(-1.0f, 1.0f)
    }
    ExifInterface.ORIENTATION_TRANSVERSE -> {
      matrix.postRotate(270f)
      matrix.preScale(-1.0f, 1.0f)
    }
    ExifInterface.ORIENTATION_NORMAL -> return bitmap
    else -> return bitmap
  }
  return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

internal fun calculateInSampleSize(
  options: BitmapFactory.Options,
  reqWidth: Int,
  reqHeight: Int,
): Int = calculateInSampleSize(options.outWidth, options.outHeight, reqWidth, reqHeight)

// Pure size math, split out so it can be unit-tested on the JVM:
// BitmapFactory.Options cannot be constructed in local unit tests (stub jar).
internal fun calculateInSampleSize(
  width: Int,
  height: Int,
  reqWidth: Int,
  reqHeight: Int,
): Int {
  var inSampleSize = 1

  if (height > reqHeight || width > reqWidth) {
    // Calculate the ratio of height and width to the requested height and width
    val heightRatio = (height.toFloat() / reqHeight.toFloat()).roundToInt()
    val widthRatio = (width.toFloat() / reqWidth.toFloat()).roundToInt()

    // Choose the largest ratio as inSampleSize value to ensure
    // that both dimensions are smaller than or equal to the requested dimensions.
    inSampleSize = max(heightRatio, widthRatio)
  }

  return inSampleSize
}

fun readFileToByteBuffer(file: File): ByteBuffer? {
  return try {
    val fileInputStream = FileInputStream(file)
    val fileChannel: FileChannel = fileInputStream.channel
    val byteBuffer = ByteBuffer.allocateDirect(fileChannel.size().toInt())
    fileChannel.read(byteBuffer)
    byteBuffer.rewind()
    fileInputStream.close()
    byteBuffer
  } catch (e: Exception) {
    e.printStackTrace()
    null
  }
}

fun isPixel10(): Boolean {
  return isPixel10(Build.MODEL)
}

internal fun isPixel10(model: String?): Boolean {
  return model != null && model.lowercase().contains("pixel 10")
}

fun isPixelDevice(): Boolean {
  return isPixelDevice(Build.MODEL)
}

internal fun isPixelDevice(model: String?): Boolean {
  return model != null && model.lowercase().contains("pixel")
}

fun Modifier.clearFocusOnKeyboardDismiss(): Modifier = composed {
  var isFocused by remember { mutableStateOf(false) }
  var keyboardAppearedSinceLastFocused by remember { mutableStateOf(false) }

  if (isFocused) {
    val imeIsVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val focusManager = LocalFocusManager.current

    LaunchedEffect(imeIsVisible) {
      if (imeIsVisible) {
        keyboardAppearedSinceLastFocused = true
      } else if (keyboardAppearedSinceLastFocused) {
        focusManager.clearFocus()
      }
    }
  }

  onFocusEvent {
    if (isFocused != it.isFocused) {
      isFocused = it.isFocused
      if (isFocused) keyboardAppearedSinceLastFocused = false
    }
  }
}

fun isAICoreSupported(allowedDeviceModels: Set<String>?): Boolean {
  return isAICoreSupported(allowedDeviceModels, android.os.Build.MODEL)
}

internal fun isAICoreSupported(
  allowedDeviceModels: Set<String>?,
  currentModel: String?,
): Boolean {
  if (allowedDeviceModels.isNullOrEmpty()) {
    Log.w(TAG, "isAICoreSupported: allowedDeviceModels is null or empty")
    return false
  }
  val normalizedCurrentModel = currentModel?.lowercase()
  if (normalizedCurrentModel == null) {
    Log.w(TAG, "isAICoreSupported: current device model is null")
    return false
  }
  val supported = allowedDeviceModels.contains(normalizedCurrentModel)
  if (!supported) {
    Log.w(
      TAG,
      "isAICoreSupported: device model '$normalizedCurrentModel' is not in the allowed list: $allowedDeviceModels",
    )
  }
  return supported
}

fun logErrorToFirebase(event: SimorghEvent, errorType: String, errorMessage: String?) {
  firebaseAnalytics?.logEvent(
    event.id,
    Bundle().apply {
      putBoolean("success", false)
      putString("error_type", errorType)
      putString("error_message", errorMessage ?: "Unknown error")
    },
  )
}

fun convertStringToJsonObject(jsonString: String): JsonObject {
  return try {
    JsonParser.parseString(jsonString).asJsonObject
  } catch (e: Exception) {
    JsonObject()
  }
}



