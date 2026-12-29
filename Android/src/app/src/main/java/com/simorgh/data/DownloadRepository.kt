package com.simorgh.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.simorgh.AppLifecycleProvider
import com.simorgh.SimorghEvent
import com.simorgh.R
import com.simorgh.firebaseAnalytics
import com.simorgh.worker.DownloadWorker
import java.util.UUID
import java.util.concurrent.Executors

private const val TAG = "AGDownloadRepository"
private const val MODEL_NAME_TAG = "modelName"
private const val TASK_ID_TAG = "taskId"

data class AGWorkInfo(val taskId: String, val modelName: String, val workId: String)

interface DownloadRepository {
  fun downloadModel(
    task: Task?,
    model: Model,
    onStatusUpdated: (model: Model, status: ModelDownloadStatus) -> Unit,
  )

  fun cancelDownloadModel(model: Model)

  fun cancelAll(onComplete: () -> Unit)

  fun observerWorkerProgress(
    workerId: UUID,
    task: Task?,
    model: Model,
    onStatusUpdated: (model: Model, status: ModelDownloadStatus) -> Unit,
  )
}

private const val DOWNLOAD_FROM_GLOBAL_MODEL_MANAGER_TASK_ID = "___"

/**
 * Repository for managing model downloads using WorkManager.
 *
 * This class provides methods to initiate model downloads, cancel downloads, observe download
 * progress, and retrieve information about enqueued or running download tasks. It utilizes
 * WorkManager to handle background download operations.
 */
class DefaultDownloadRepository(
  private val context: Context,
  private val lifecycleProvider: AppLifecycleProvider,
) : DownloadRepository {
  private val workManager = WorkManager.getInstance(context)

  /**
   * LiveData observers registered via observeForever, keyed by worker id.
   *
   * observeForever observers are never removed automatically: without this registry every
   * download leaked an observer (holding the model, task and status callback) for the life of
   * the process, and re-observing a finished worker immediately replayed its terminal state,
   * duplicating the success/failure notification and analytics event.
   */
  private data class ObservedDownload(
    val modelName: String,
    val liveData: LiveData<WorkInfo?>,
    val observer: Observer<WorkInfo?>,
  )

  private val observedDownloads = mutableMapOf<UUID, ObservedDownload>()

  private fun removeDownloadObserver(workerId: UUID) {
    val observed = synchronized(observedDownloads) { observedDownloads.remove(workerId) } ?: return
    // LiveData.removeObserver must run on the main thread, but cancelAll() is called from
    // Dispatchers.IO (loadModelAllowlist -> processPendingDownloads). Posting the removal
    // before cancelling still wins the race: it is enqueued on the main handler ahead of the
    // CANCELLED update WorkManager posts afterwards.
    if (Looper.myLooper() == Looper.getMainLooper()) {
      observed.liveData.removeObserver(observed.observer)
    } else {
      Handler(Looper.getMainLooper()).post { observed.liveData.removeObserver(observed.observer) }
    }
  }

  private fun removeDownloadObservers(modelName: String? = null) {
    val workerIds =
      synchronized(observedDownloads) {
        observedDownloads.filterValues { modelName == null || it.modelName == modelName }.keys.toList()
      }
    workerIds.forEach { removeDownloadObserver(it) }
  }
  /**
   * Stores the start time of a model download.
   *
   * We use SharedPreferences to persist the download start times. This ensures that the data is
   * still available after the app restarts. The key is the model name and the value is the download
   * start time in milliseconds.
   */
  private val downloadStartTimeSharedPreferences =
    context.getSharedPreferences("download_start_time_ms", Context.MODE_PRIVATE)

  override fun downloadModel(
    task: Task?,
    model: Model,
    onStatusUpdated: (model: Model, status: ModelDownloadStatus) -> Unit,
  ) {
    // Create input data.
    val builder = Data.Builder()
    // model.totalBytes already includes the extra data files (see Model.preProcess),
    // so adding them again double-counted them: progress never reached 100% and the
    // remaining-time estimate was inflated for models with extra files. Compute from
    // the raw sizes so the value is also right before preProcess() has run.
    val totalBytes = model.sizeInBytes + model.extraDataFiles.sumOf { it.sizeInBytes }
    val inputDataBuilder =
      builder
        .putString(KEY_MODEL_NAME, model.name)
        .putString(KEY_MODEL_URL, model.url)
        .putString(KEY_MODEL_COMMIT_HASH, model.version)
        .putString(
          KEY_MODEL_DOWNLOAD_MODEL_DIR,
          if (model.imported) IMPORTS_DIR else model.normalizedName,
        )
        .putString(KEY_MODEL_DOWNLOAD_FILE_NAME, model.downloadFileName)
        .putBoolean(KEY_MODEL_IS_ZIP, model.isZip)
        .putString(KEY_MODEL_UNZIPPED_DIR, model.unzipDir)
        .putLong(KEY_MODEL_TOTAL_BYTES, totalBytes)
        .putBoolean(KEY_MODEL_IS_IMPORTED, model.imported)

    if (model.extraDataFiles.isNotEmpty()) {
      inputDataBuilder
        .putString(KEY_MODEL_EXTRA_DATA_URLS, model.extraDataFiles.joinToString(",") { it.url })
        .putString(
          KEY_MODEL_EXTRA_DATA_DOWNLOAD_FILE_NAMES,
          model.extraDataFiles.joinToString(",") { it.downloadFileName },
        )
    }
    if (model.accessToken != null) {
      inputDataBuilder.putString(KEY_MODEL_DOWNLOAD_ACCESS_TOKEN, model.accessToken)
    }
    val inputData = inputDataBuilder.build()

    // Create worker request.
    val downloadWorkRequest =
      OneTimeWorkRequestBuilder<DownloadWorker>()
        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        // Wait for connectivity instead of failing instantly while offline,
        // and retry transient failures with exponential backoff (the worker
        // returns Result.retry() for those). Resume via the ".tmp" file makes
        // each retry continue where the previous attempt stopped.
        .setConstraints(
          Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        )
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
        .setInputData(inputData)
        .addTag("$MODEL_NAME_TAG:${model.name}")
        .addTag("$TASK_ID_TAG:${task?.id ?: ""}")
        .build()

    val workerId = downloadWorkRequest.id

    // Start! KEEP (not REPLACE): a double tap or a second screen requesting
    // the same model must not cancel and restart the running download.
    workManager.enqueueUniqueWork(model.name, ExistingWorkPolicy.KEEP, downloadWorkRequest)

    // Observe progress.
    observerWorkerProgress(
      workerId = workerId,
      task = task,
      model = model,
      onStatusUpdated = onStatusUpdated,
    )
  }

  override fun cancelDownloadModel(model: Model) {
    // Drop the observer first so the CANCELLED callback cannot fire after the caller has
    // already deleted the model / restarted the download and clobber the newer status.
    removeDownloadObservers(modelName = model.name)
    // The observer is gone, so the CANCELLED callback that normally clears the
    // recorded start time will never fire. Clear it here, otherwise the next
    // download of this model would keep the stale start (ENQUEUED only records
    // a start when none exists) and report a hugely inflated duration.
    downloadStartTimeSharedPreferences.edit { remove(model.name) }
    workManager.cancelAllWorkByTag("$MODEL_NAME_TAG:${model.name}")
  }

  override fun cancelAll(onComplete: () -> Unit) {
    // Same stale-callback guard as cancelDownloadModel: processPendingDownloads cancels
    // everything and immediately restarts partial downloads, and a late CANCELLED from the
    // old worker used to overwrite the new download's IN_PROGRESS status.
    removeDownloadObservers()
    // Same stale-start guard as cancelDownloadModel, for every model: the
    // removed observers will never clear their recorded start times, and the
    // downloads restarted right after this must record a fresh start.
    downloadStartTimeSharedPreferences.edit { clear() }
    workManager
      .cancelAllWork()
      .result
      .addListener({ onComplete() }, Executors.newSingleThreadExecutor())
  }

  override fun observerWorkerProgress(
    workerId: UUID,
    task: Task?,
    model: Model,
    onStatusUpdated: (model: Model, status: ModelDownloadStatus) -> Unit,
  ) {
    // Re-observing the same worker replaces the previous observer instead of stacking a
    // second one that would replay the current state.
    removeDownloadObserver(workerId)
    val liveData = workManager.getWorkInfoByIdLiveData(workerId)
    val observer = Observer<WorkInfo?> { workInfo ->
      if (workInfo != null) {
        when (workInfo.state) {
          WorkInfo.State.ENQUEUED -> {
            // Report IN_PROGRESS while queued too; otherwise the UI keeps
            // showing NOT_DOWNLOADED until the first byte arrives and the
            // user can start the same download a second time.
            onStatusUpdated(
              model,
              ModelDownloadStatus(
                status = ModelDownloadStatusType.IN_PROGRESS,
                totalBytes = model.totalBytes,
              ),
            )
            // Only the first ENQUEUED records the start (and logs "start"):
            // WorkManager replays ENQUEUED when the observer is re-registered
            // after a process restart and again before a backoff retry, and
            // overwriting the start each time under-reported the duration
            // and duplicated the start event.
            if (
              shouldRecordDownloadStart(
                downloadStartTimeSharedPreferences.getLong(model.name, 0L)
              )
            ) {
              downloadStartTimeSharedPreferences.edit {
                putLong(model.name, System.currentTimeMillis())
              }
              firebaseAnalytics?.logEvent(
                SimorghEvent.MODEL_DOWNLOAD.id,
                bundleOf("event_type" to "start", "model_id" to model.name),
              )
            }
          }

          WorkInfo.State.RUNNING -> {
            val receivedBytes = workInfo.progress.getLong(KEY_MODEL_DOWNLOAD_RECEIVED_BYTES, 0L)
            val downloadRate = workInfo.progress.getLong(KEY_MODEL_DOWNLOAD_RATE, 0L)
            val remainingSeconds = workInfo.progress.getLong(KEY_MODEL_DOWNLOAD_REMAINING_MS, 0L)
            val startUnzipping = workInfo.progress.getBoolean(KEY_MODEL_START_UNZIPPING, false)

            if (!startUnzipping) {
              run {
                onStatusUpdated(
                  model,
                  ModelDownloadStatus(
                    status = ModelDownloadStatusType.IN_PROGRESS,
                    totalBytes = model.totalBytes,
                    receivedBytes = receivedBytes,
                    bytesPerSecond = downloadRate,
                    remainingMs = remainingSeconds,
                  ),
                )
              }
            } else {
              onStatusUpdated(
                model,
                ModelDownloadStatus(status = ModelDownloadStatusType.UNZIPPING),
              )
            }
          }

          WorkInfo.State.SUCCEEDED -> {
            Log.d("repo", "worker %s success".format(workerId.toString()))
            onStatusUpdated(model, ModelDownloadStatus(status = ModelDownloadStatusType.SUCCEEDED))
            sendNotification(
              title = context.getString(R.string.notification_title_success),
              text = context.getString(R.string.notification_content_success).format(model.name),
              taskId = task?.id ?: DOWNLOAD_FROM_GLOBAL_MODEL_MANAGER_TASK_ID,
              modelName = model.name,
            )

            logDownloadFinished(eventType = "success", modelName = model.name)
          }

          WorkInfo.State.FAILED,
          WorkInfo.State.CANCELLED -> {
            var status = ModelDownloadStatusType.FAILED
            val errorMessage = workInfo.outputData.getString(KEY_MODEL_DOWNLOAD_ERROR_MESSAGE) ?: ""
            Log.d(
              "repo",
              "worker %s FAILED or CANCELLED: %s".format(workerId.toString(), errorMessage),
            )
            if (workInfo.state == WorkInfo.State.CANCELLED) {
              status = ModelDownloadStatusType.NOT_DOWNLOADED
            } else {
              sendNotification(
                title = context.getString(R.string.notification_title_fail),
                text = context.getString(R.string.notification_content_fail).format(model.name),
                taskId = "",
                // The model name is the notification identity here:
                // sendNotification derives both the PendingIntent request
                // code and the notification id from taskId + modelName, so
                // passing "" for both made every model's failure
                // notification share one id and silently replace the
                // previous model's. The empty taskId still opens the main
                // screen on tap, as before.
                modelName = model.name,
              )
            }
            onStatusUpdated(
              model,
              ModelDownloadStatus(status = status, errorMessage = errorMessage),
            )

            // TODO: Add failure reasons
            logDownloadFinished(eventType = "failure", modelName = model.name)
          }

          else -> {}
        }
        if (workInfo.state.isFinished) {
          removeDownloadObserver(workerId)
        }
      }
    }
    synchronized(observedDownloads) {
      observedDownloads[workerId] =
        ObservedDownload(modelName = model.name, liveData = liveData, observer = observer)
    }
    liveData.observeForever(observer)
  }

  /**
   * Logs the terminal download event and clears the recorded start time.
   *
   * `duration_ms` is omitted when there is no trustworthy start time (never
   * recorded, already cleared, or in the future after the clock moved
   * backwards): the old `now - startTime` reported a ~55-year duration for a
   * missing start (0) and a negative one for a future start.
   */
  private fun logDownloadFinished(eventType: String, modelName: String) {
    val startTime = downloadStartTimeSharedPreferences.getLong(modelName, 0L)
    val duration =
      validDownloadDurationMillis(
        startTimeMillis = startTime,
        nowMillis = System.currentTimeMillis(),
      )
    firebaseAnalytics?.logEvent(
      SimorghEvent.MODEL_DOWNLOAD.id,
      if (duration != null) {
        bundleOf(
          "event_type" to eventType,
          "model_id" to modelName,
          "duration_ms" to duration,
        )
      } else {
        bundleOf("event_type" to eventType, "model_id" to modelName)
      },
    )
    downloadStartTimeSharedPreferences.edit { remove(modelName) }
  }

  private fun sendNotification(title: String, text: String, taskId: String, modelName: String) {
    // Don't send notification if app is in foreground.
    if (lifecycleProvider.isAppInForeground) {
      return
    }

    val channelId = "download_notification"
    val channelName = "Simorgh download notification"

    // Create the NotificationChannel, but only on API 26+ because
    // the NotificationChannel class is new and not in the support library
    val importance = NotificationManager.IMPORTANCE_HIGH
    val channel = NotificationChannel(channelId, channelName, importance)
    val notificationManager: NotificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    notificationManager.createNotificationChannel(channel)

    val intent: Intent
    if (taskId.isEmpty()) {
      // If taskId is empty, it's a failed download. Just open the app's main screen.
      // getLaunchIntentForPackage can return null; the !! used to crash the
      // download-completion notification path in that case.
      intent =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
          ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
    }
    // Download from global model manager. Open the global model manager screen.
    else if (taskId == DOWNLOAD_FROM_GLOBAL_MODEL_MANAGER_TASK_ID) {
      intent =
        Intent(Intent.ACTION_VIEW, "simorgh://global_model_manager".toUri())
          .apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            // Keep the tap inside this app: another app claiming the simorgh scheme
            // must not be able to intercept notification taps.
            setPackage(context.packageName)
          }
    } else {
      // Build the deep link with encoded path segments. Model names contain spaces
      // ("Gemma 3 1B IT") and an imported model name can contain '/', which used to
      // add a path segment and make the tap silently do nothing (the nav graph reads
      // taskId/modelName from the last two segments).
      val deeplink =
        Uri.Builder()
          .scheme("simorgh")
          .authority("model")
          .appendPath(taskId)
          .appendPath(modelName)
          .build()
      intent =
        Intent(Intent.ACTION_VIEW, deeplink).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK
          setPackage(context.packageName)
        }
    }

    // Create a PendingIntent
    val pendingIntent: PendingIntent =
      PendingIntent.getActivity(
        context,
        // Distinct request code per model/task, otherwise every download
        // notification shares (and overwrites) the same PendingIntent.
        (taskId + modelName).hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val builder =
      NotificationCompat.Builder(context, channelId)
        // TODO: replace icon.
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(text)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)

    with(NotificationManagerCompat.from(context)) {
      // notificationId is a unique int for each notification that you must define
      if (
        ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
      ) {
        // Permission not granted, return or handle accordingly. In real app, request permission.
        return
      }
      // One notification id per model: id 1 for everything meant parallel
      // downloads overwrote each other's success/failure notifications.
      notify((taskId + modelName).hashCode(), builder.build())
    }
  }
}


