package com.simorgh.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.simorgh.R
import com.simorgh.data.KEY_MODEL_COMMIT_HASH
import com.simorgh.data.KEY_MODEL_DOWNLOAD_ACCESS_TOKEN
import com.simorgh.data.KEY_MODEL_DOWNLOAD_ERROR_MESSAGE
import com.simorgh.data.KEY_MODEL_DOWNLOAD_FILE_NAME
import com.simorgh.data.KEY_MODEL_DOWNLOAD_MODEL_DIR
import com.simorgh.data.KEY_MODEL_DOWNLOAD_RATE
import com.simorgh.data.KEY_MODEL_DOWNLOAD_RECEIVED_BYTES
import com.simorgh.data.KEY_MODEL_DOWNLOAD_REMAINING_MS
import com.simorgh.data.KEY_MODEL_EXTRA_DATA_DOWNLOAD_FILE_NAMES
import com.simorgh.data.KEY_MODEL_EXTRA_DATA_URLS
import com.simorgh.data.KEY_MODEL_IS_IMPORTED
import com.simorgh.data.KEY_MODEL_IS_ZIP
import com.simorgh.data.KEY_MODEL_NAME
import com.simorgh.data.KEY_MODEL_START_UNZIPPING
import com.simorgh.data.KEY_MODEL_TOTAL_BYTES
import com.simorgh.data.KEY_MODEL_UNZIPPED_DIR
import com.simorgh.data.KEY_MODEL_URL
import com.simorgh.data.TMP_FILE_EXT
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "AGDownloadWorker"

// Without timeouts a stalled connection (common on filtered/flaky networks)
// hangs the worker forever: the foreground notification never clears and
// the partial file is never retried/resumed. Read timeout only fires when
// no bytes arrive for this long, so slow-but-alive downloads are fine.
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000

data class UrlAndFileName(val url: String, val fileName: String)

private const val FOREGROUND_NOTIFICATION_CHANNEL_ID = "model_download_channel_foreground"
private var channelCreated = false

class DownloadWorker(context: Context, params: WorkerParameters) :
  CoroutineWorker(context, params) {
  private val externalFilesDir = context.getExternalFilesDir(null)

  private val notificationManager =
    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  // Unique notification id.
  private val notificationId: Int = params.id.hashCode()

  init {
    if (!channelCreated) {
      // Create a notification channel for showing notifications for model downloading progress.
      val channel =
        NotificationChannel(
            FOREGROUND_NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            // Make it silent.
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = context.getString(R.string.notification_channel_description) }
      notificationManager.createNotificationChannel(channel)
      channelCreated = true
    }
  }

  override suspend fun doWork(): Result {
    val fileUrl = inputData.getString(KEY_MODEL_URL)
    val modelName = inputData.getString(KEY_MODEL_NAME) ?: "Model"
    val version = inputData.getString(KEY_MODEL_COMMIT_HASH)
    val fileName = inputData.getString(KEY_MODEL_DOWNLOAD_FILE_NAME)
    val modelDir = inputData.getString(KEY_MODEL_DOWNLOAD_MODEL_DIR)
    val isModelImported = inputData.getBoolean(KEY_MODEL_IS_IMPORTED, false)
    val isZip = inputData.getBoolean(KEY_MODEL_IS_ZIP, false)
    val unzippedDir = inputData.getString(KEY_MODEL_UNZIPPED_DIR)
    val extraDataFileUrls = inputData.getString(KEY_MODEL_EXTRA_DATA_URLS)?.split(",") ?: listOf()
    val extraDataFileNames =
      inputData.getString(KEY_MODEL_EXTRA_DATA_DOWNLOAD_FILE_NAMES)?.split(",") ?: listOf()
    val totalBytes = inputData.getLong(KEY_MODEL_TOTAL_BYTES, 0L)
    val accessToken = inputData.getString(KEY_MODEL_DOWNLOAD_ACCESS_TOKEN)

    return withContext(Dispatchers.IO) {
      if (fileUrl == null || fileName == null || version == null || modelDir == null) {
        Result.failure(
          Data.Builder()
            .putString(KEY_MODEL_DOWNLOAD_ERROR_MESSAGE, "Missing download parameters")
            .build()
        )
      } else {
        return@withContext try {
          // Set the worker as a foreground service immediately.
          setForeground(createForegroundInfo(progress = 0, modelName = modelName))

          // Collect data for all files.
          val allFiles: MutableList<UrlAndFileName> = mutableListOf()
          allFiles.add(UrlAndFileName(url = fileUrl, fileName = fileName))
          // URLs/names travel as comma-joined strings; a comma inside a URL or
          // file name would desync the two lists and crash with
          // IndexOutOfBoundsException. Fail cleanly instead.
          if (extraDataFileUrls.size != extraDataFileNames.size) {
            throw IOException(
              "Extra data file list mismatch: ${extraDataFileUrls.size} urls vs " +
                "${extraDataFileNames.size} names"
            )
          }
          for (index in extraDataFileUrls.indices) {
            allFiles.add(
              UrlAndFileName(url = extraDataFileUrls[index], fileName = extraDataFileNames[index])
            )
          }
          Log.d(TAG, "About to download: $allFiles")

          // Fail fast when there is clearly not enough free space, instead of
          // burning the user's data quota and dying mid-download. Partial
          // ".tmp" files already on disk count towards the total.
          if (totalBytes > 0) {
            val baseDir = applicationContext.getExternalFilesDir(null)
            val usable = baseDir?.usableSpace ?: 0L
            // Bytes already sitting in partial ".tmp" files do not need to be
            // downloaded (or stored) again.
            val alreadyOnDisk =
              if (baseDir == null) {
                0L
              } else {
                val modelBase =
                  if (isModelImported) File(baseDir, modelDir)
                  else File(baseDir, listOf(modelDir, version).joinToString(File.separator))
                modelBase
                  .walkTopDown()
                  .filter { it.isFile && it.name.endsWith(".$TMP_FILE_EXT") }
                  .sumOf { it.length() }
              }
            val stillNeeded = (totalBytes - alreadyOnDisk).coerceAtLeast(0L)
            if (usable in 1 until stillNeeded) {
              throw IOException(
                "Not enough storage: need ${stillNeeded / (1024 * 1024)} MB more, " +
                  "only ${usable / (1024 * 1024)} MB free"
              )
            }
          }

          // Download them in sequence.
          // TODO: maybe consider downloading them in parallel.
          var downloadedBytes = 0L
          val bytesReadSizeBuffer: MutableList<Long> = mutableListOf()
          val bytesReadLatencyBuffer: MutableList<Long> = mutableListOf()
          for (file in allFiles) {
            val url = URL(file.url)

            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            // Never leak the HF token to another host (extra data files and
            // imported models can point anywhere).
            if (accessToken != null && com.simorgh.data.isHuggingFaceUrl(file.url)) {
              Log.d(TAG, "Using access token for download (length=${accessToken.length})")
              connection.setRequestProperty("Authorization", "Bearer $accessToken")
            }

            // Prepare output file's dir.
            val outputDir =
              if (isModelImported) {
                File(applicationContext.getExternalFilesDir(null), modelDir)
              } else {
                File(
                  applicationContext.getExternalFilesDir(null),
                  listOf(modelDir, version).joinToString(separator = File.separator),
                )
              }
            if (!outputDir.exists()) {
              outputDir.mkdirs()
            }

            // Read the tmp file and see if it is partially downloaded.
            val outputTmpFile =
              if (isModelImported) {
                File(
                  applicationContext.getExternalFilesDir(null),
                  listOf(modelDir, "${file.fileName}.$TMP_FILE_EXT")
                    .joinToString(separator = File.separator),
                )
              } else {
                File(
                  applicationContext.getExternalFilesDir(null),
                  listOf(modelDir, version, "${file.fileName}.$TMP_FILE_EXT")
                    .joinToString(separator = File.separator),
                )
              }
            val outputFileBytes = outputTmpFile.length()
            if (outputFileBytes > 0) {
              Log.d(
                TAG,
                "File '${outputTmpFile.name}' partial size: ${outputFileBytes}. Trying to resume download",
              )
              connection.setRequestProperty("Range", "bytes=${outputFileBytes}-")
              // Force the server to send non-compressed data to make download resuming work.
              connection.setRequestProperty("Accept-Encoding", "identity")
            }
            connection.connect()
            Log.d(TAG, "response code: ${connection.responseCode}")

            // Only append when the server really resumed where the partial file ends.
            // A 200 answer to a Range request means the whole file is coming again;
            // appending it to the partial file would corrupt the model.
            var appendToTmpFile = false
            var fileAlreadyComplete = false
            if (connection.responseCode == HttpURLConnection.HTTP_PARTIAL) {
              val contentRange = connection.getHeaderField("Content-Range")
              val startByte =
                contentRange?.substringAfter("bytes ")?.substringBefore("-")?.toLongOrNull()
              if (outputFileBytes > 0 && startByte == outputFileBytes) {
                appendToTmpFile = true
                downloadedBytes += startByte
                Log.d(TAG, "Resuming download at byte $startByte.")
              } else {
                // The server resumed at a different offset than our partial file.
                // Drop the partial file so the next attempt starts clean.
                outputTmpFile.delete()
                throw IOException(
                  "Unexpected Content-Range '$contentRange' for partial size $outputFileBytes"
                )
              }
            } else if (connection.responseCode == HttpURLConnection.HTTP_OK) {
              Log.d(TAG, "Download starts from beginning.")
            } else if (connection.responseCode == 416 && outputFileBytes > 0) {
              // Range not satisfiable. When the tmp file already holds every
              // byte of the remote file (the process died after the last byte
              // but before the rename), the server answers 416 with
              // "Content-Range: bytes */<total>" and total == partial size:
              // the file is complete, so keep it and go straight to the
              // rename instead of deleting gigabytes and downloading them
              // again. Any other 416 means the partial no longer matches the
              // remote file; drop it so the next attempt starts clean.
              val remoteTotalBytes =
                connection
                  .getHeaderField("Content-Range")
                  ?.substringAfter("*/", "")
                  ?.trim()
                  ?.toLongOrNull()
              if (remoteTotalBytes != null && remoteTotalBytes > 0 &&
                  outputFileBytes == remoteTotalBytes) {
                fileAlreadyComplete = true
                downloadedBytes += outputFileBytes
                Log.d(TAG, "Tmp file already complete ($outputFileBytes bytes); skipping download.")
              } else {
                outputTmpFile.delete()
                throw IOException("HTTP 416 for partial size $outputFileBytes; partial file dropped")
              }
            } else {
              throw IOException("HTTP error code: ${connection.responseCode}")
            }

            val expectedBytesThisSession =
              if (fileAlreadyComplete) 0L else connection.contentLengthLong
            var bytesWrittenThisSession = 0L
            if (!fileAlreadyComplete) {
              connection.inputStream.use { inputStream ->
                FileOutputStream(outputTmpFile, appendToTmpFile).use { outputStream ->

                  val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                  var bytesRead: Int
                  var lastSetProgressTs: Long = 0
                  var deltaBytes = 0L
                  while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    // WorkManager cancellation does not interrupt a blocking socket
                    // read by itself; without this check a cancelled download keeps
                    // writing and can rename the final file back into existence
                    // after the user cancelled (and the model dir was deleted).
                    if (isStopped) {
                      outputStream.close()
                      inputStream.close()
                      connection.disconnect()
                      throw java.util.concurrent.CancellationException("Download cancelled")
                    }
                    outputStream.write(buffer, 0, bytesRead)
                    bytesWrittenThisSession += bytesRead
                    downloadedBytes += bytesRead
                    deltaBytes += bytesRead

                    // Report progress every 200 ms.
                    val curTs = System.currentTimeMillis()
                    if (curTs - lastSetProgressTs > 200) {
                      // Calculate download rate.
                      var bytesPerMs = 0f
                      if (lastSetProgressTs != 0L) {
                        if (bytesReadSizeBuffer.size == 5) {
                          bytesReadSizeBuffer.removeAt(0)
                        }
                        bytesReadSizeBuffer.add(deltaBytes)
                        if (bytesReadLatencyBuffer.size == 5) {
                          bytesReadLatencyBuffer.removeAt(0)
                        }
                        bytesReadLatencyBuffer.add(curTs - lastSetProgressTs)
                        deltaBytes = 0L
                        bytesPerMs = bytesReadSizeBuffer.sum().toFloat() / bytesReadLatencyBuffer.sum()
                      }

                      // Calculate remaining seconds
                      var remainingMs = 0f
                      if (bytesPerMs > 0f && totalBytes > 0L) {
                        remainingMs = ((totalBytes - downloadedBytes).coerceAtLeast(0L)) / bytesPerMs
                      }

                      setProgress(
                        Data.Builder()
                          .putLong(KEY_MODEL_DOWNLOAD_RECEIVED_BYTES, downloadedBytes)
                          .putLong(KEY_MODEL_DOWNLOAD_RATE, (bytesPerMs * 1000).toLong())
                          .putLong(KEY_MODEL_DOWNLOAD_REMAINING_MS, remainingMs.toLong())
                          .build()
                      )
                      setForeground(
                        createForegroundInfo(
                          progress = if (totalBytes > 0) (downloadedBytes * 100 / totalBytes).toInt().coerceIn(0, 100) else 0,
                          modelName = modelName,
                        )
                      )
                      Log.d(TAG, "downloadedBytes: $downloadedBytes")
                      lastSetProgressTs = curTs
                    }
                  }

                }
              }
            }
            connection.disconnect()

            // A stream that ends early must not be reported as a finished download.
            if (expectedBytesThisSession >= 0 && bytesWrittenThisSession != expectedBytesThisSession) {
              throw IOException(
                "Incomplete download: got $bytesWrittenThisSession of $expectedBytesThisSession bytes"
              )
            }

            if (isStopped) {
              throw java.util.concurrent.CancellationException("Download cancelled")
            }
            // Rename the tmp file to the original file name by removing only the
            // trailing tmp suffix. replace() removed every occurrence in the whole
            // path, so a model file (or directory) whose name itself contains
            // ".tmp" -- e.g. an imported "model.tmp.task" -- was renamed to the
            // wrong file ("model.task") and the downloaded model was never found
            // under its real name.
            val originalFilePath = outputTmpFile.absolutePath.removeSuffix(".$TMP_FILE_EXT")
            val originalFile = File(originalFilePath)
            if (originalFile.exists()) {
              originalFile.delete()
            }
            if (!outputTmpFile.renameTo(originalFile)) {
              throw IOException("Could not move downloaded file to ${originalFile.name}")
            }
            Log.d(TAG, "Download done")

            // Unzip if the downloaded file is a zip. Only the main model file
            // is the zip; running this for extra data files too would try to
            // re-open the already-deleted zip and fail the whole download.
            if (isZip && unzippedDir != null && file.fileName == fileName) {
              setProgress(Data.Builder().putBoolean(KEY_MODEL_START_UNZIPPING, true).build())

              // Prepare target dir.
              val destDir =
                File(
                  externalFilesDir,
                  listOf(modelDir, version, unzippedDir).joinToString(File.separator),
                )
              if (!destDir.exists()) {
                destDir.mkdirs()
              }

              // Unzip. The stream is closed with use{} so a zip-slip or IO
              // failure mid-extraction does not leak the file descriptor.
              val unzipBuffer = ByteArray(4096)
              val zipFilePath =
                "${externalFilesDir}${File.separator}$modelDir${File.separator}$version${File.separator}${fileName}"
              val destDirCanonicalPath = destDir.canonicalPath
              // Cap the extracted size at the free space: a zip bomb (or a
              // corrupt/hostile archive) must not fill the disk. The pre-download
              // storage check only accounted for the compressed size.
              val maxExtractedBytes = destDir.usableSpace
              var extractedBytes = 0L
              ZipInputStream(BufferedInputStream(FileInputStream(zipFilePath))).use { zipIn ->
                var zipEntry: ZipEntry? = zipIn.nextEntry
                while (zipEntry != null) {
                  // Guard against zip-slip: an entry like "../../x" must never
                  // be written outside the destination directory. An entry that
                  // resolves to the destination itself ("./", "." -- common in
                  // archives made with `zip -r`) is not an escape; skipping it
                  // instead of throwing keeps such downloads working.
                  val targetFile = File(destDir, zipEntry.name)
                  val targetCanonicalPath = targetFile.canonicalPath
                  if (targetCanonicalPath == destDirCanonicalPath) {
                    zipIn.closeEntry()
                    zipEntry = zipIn.nextEntry
                    continue
                  }
                  if (!targetCanonicalPath.startsWith(destDirCanonicalPath + File.separator)) {
                    throw IOException("Zip entry escapes destination dir: ${zipEntry.name}")
                  }
                  val filePath = targetFile.absolutePath

                  // Extract files.
                  if (!zipEntry.isDirectory) {
                    targetFile.parentFile?.mkdirs()
                    FileOutputStream(filePath).use { curBos ->
                      var len: Int
                      while (zipIn.read(unzipBuffer).also { len = it } > 0) {
                        if (isStopped) {
                          throw java.util.concurrent.CancellationException("Download cancelled")
                        }
                        extractedBytes += len
                        if (maxExtractedBytes > 0 && extractedBytes > maxExtractedBytes) {
                          throw IOException(
                            "Extracted size exceeds free storage ($maxExtractedBytes bytes)"
                          )
                        }
                        curBos.write(unzipBuffer, 0, len)
                      }
                    }
                  }
                  // Create dir.
                  else {
                    File(filePath).mkdirs()
                  }

                  zipIn.closeEntry()
                  zipEntry = zipIn.nextEntry
                }
              }

              // Delete the original file.
              val zipFile = File(zipFilePath)
              zipFile.delete()
            }
          }
          Result.success()
        } catch (e: Exception) {
          // IOException covers network/storage, but malformed input data or
          // URLs throw other exceptions; report them as a clean failure with
          // a message instead of crashing the worker silently.
          Log.e(TAG, e.message, e)
          // Transient failures (network drop, timeout, 429, 5xx) retry with
          // backoff and resume from the ".tmp" file; permanent ones (401,
          // 403, 404, storage) fail immediately with a message.
          val msg = e.message ?: ""
          val httpCode =
            Regex("HTTP error code: (\\d+)").find(msg)?.groupValues?.get(1)?.toIntOrNull()
          // A connection that drops mid-download surfaces as a
          // SocketException ("Connection reset") from the stream read, an
          // EOFException, or our own incomplete-download check when the
          // stream ends cleanly but short -- none of which matched the
          // list below, so the classic flaky/filtered-network failure
          // failed permanently instead of retrying and resuming from the
          // ".tmp" file. Storage errors stay permanent: they are plain
          // IOExceptions with other messages.
          val transient =
            e is java.net.UnknownHostException ||
              e is java.net.SocketTimeoutException ||
              e is java.net.SocketException ||
              e is java.io.EOFException ||
              msg.startsWith("Incomplete download:") ||
              httpCode == 408 ||
              httpCode == 429 ||
              (httpCode != null && httpCode >= 500)
          if (transient && runAttemptCount < 5 && !isStopped) {
            Log.d(TAG, "Transient download failure, will retry (attempt $runAttemptCount)")
            Result.retry()
          } else {
            Result.failure(
              Data.Builder()
                .putString(KEY_MODEL_DOWNLOAD_ERROR_MESSAGE, e.message ?: e.javaClass.simpleName)
                .build()
            )
          }
        }
      }
    }
  }

  override suspend fun getForegroundInfo(): ForegroundInfo {
    // Initial progress is 0
    return createForegroundInfo(0)
  }

  /**
   * Creates a [ForegroundInfo] object for the download worker's ongoing notification. This
   * notification is used to keep the worker running in the foreground, indicating to the user that
   * an active download is in progress.
   */
  private fun createForegroundInfo(progress: Int, modelName: String? = null): ForegroundInfo {
    // Create a notification for the foreground service
    var title = applicationContext.getString(R.string.notification_downloading_model)
    if (modelName != null) {
      title = applicationContext.getString(R.string.notification_downloading_model_name, modelName)
    }
    val content = applicationContext.getString(R.string.notification_download_progress, progress)

    val intent =
      Intent(applicationContext, Class.forName("com.simorgh.MainActivity")).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        applicationContext,
        0,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val notification =
      NotificationCompat.Builder(applicationContext, FOREGROUND_NOTIFICATION_CHANNEL_ID)
        .setContentTitle(title)
        .setContentText(content)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setOngoing(true) // Makes the notification non-dismissable
        .setProgress(100, progress, false) // Show progress
        .setContentIntent(pendingIntent)
        .build()

    return ForegroundInfo(
      notificationId,
      notification,
      ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )
  }
}


