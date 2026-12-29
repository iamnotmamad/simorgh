package com.simorgh.ui.modelmanager

import android.content.Context
import android.util.Log
import androidx.activity.result.ActivityResult
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.AppLifecycleProvider
import com.simorgh.BuildConfig
import com.simorgh.R
import com.simorgh.common.ProjectConfig
import com.simorgh.common.SystemPromptHelper
import com.simorgh.common.getJsonResponse
import com.simorgh.common.isAICoreSupported
import com.simorgh.customtasks.common.CustomTask
import com.simorgh.data.Accelerator
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Category
import com.simorgh.data.Config
import com.simorgh.data.ConfigKeys
import com.simorgh.data.DataStoreRepository
import com.simorgh.data.DownloadRepository
import com.simorgh.data.EMPTY_MODEL
import com.simorgh.data.IMPORTS_DIR
import com.simorgh.data.Model
import com.simorgh.data.ModelAllowlist
import com.simorgh.data.ModelCapability
import com.simorgh.data.ModelDownloadStatus
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.NumberSliderConfig
import com.simorgh.data.RuntimeType
import com.simorgh.data.SOC
import com.simorgh.data.SystemPromptRepository
import com.simorgh.data.TMP_FILE_EXT
import com.simorgh.data.Task
import com.simorgh.data.ValueType
import com.simorgh.data.createLlmChatConfigs
import com.simorgh.proto.AccessTokenData
import com.simorgh.proto.ImportedModel
import com.simorgh.proto.Theme
import com.simorgh.runtime.aicore.AICoreModelHelper
import com.google.ai.edge.litertlm.Contents
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlin.collections.sortedWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.ResponseTypeValues

private const val TAG = "AGModelManagerViewModel"
private const val TEXT_INPUT_HISTORY_MAX_SIZE = 50
private const val MODEL_ALLOWLIST_FILENAME = "model_allowlist.json"
private const val MODEL_ALLOWLIST_TEST_FILENAME = "model_allowlist_test.json"
private const val ALLOWLIST_BASE_URL =
  "https://raw.githubusercontent.com/iamnotmamad/simorgh/refs/heads/main/model_allowlists"

private const val TEST_MODEL_ALLOW_LIST = ""

data class ModelInitializationStatus(
  val status: ModelInitializationStatusType,
  var error: String = "",
  var initializedBackends: Set<String> = setOf(),
) {
  fun isFirstInitialization(model: Model): Boolean {
    val backend =
      model.getStringConfigValue(key = ConfigKeys.ACCELERATOR, defaultValue = Accelerator.GPU.label)
    return !initializedBackends.contains(backend)
  }
}

enum class ModelInitializationStatusType {
  NOT_INITIALIZED,
  INITIALIZING,
  INITIALIZED,
  ERROR,
}

enum class TokenStatus {
  NOT_STORED,
  EXPIRED,
  NOT_EXPIRED,
}

enum class TokenRequestResultType {
  FAILED,
  SUCCEEDED,
  USER_CANCELLED,
}

data class TokenStatusAndData(val status: TokenStatus, val data: AccessTokenData?)

data class TokenRequestResult(val status: TokenRequestResultType, val errorMessage: String? = null)

data class ModelManagerUiState(
  /** A list of tasks available in the application. */
  val tasks: List<Task>,

  /** Tasks grouped by category. */
  val tasksByCategory: Map<String, List<Task>>,

  /** A map that tracks the download status of each model, indexed by model name. */
  val modelDownloadStatus: Map<String, ModelDownloadStatus>,

  /** A map that tracks the initialization status of each model, indexed by model name. */
  val modelInitializationStatus: Map<String, ModelInitializationStatus>,

  /** Whether the app is loading and processing the model allowlist. */
  val loadingModelAllowlist: Boolean = true,

  /** The error message when loading the model allowlist. */
  val loadingModelAllowlistError: String = "",

  /** The currently selected model. */
  val selectedModel: Model = EMPTY_MODEL,

  /** The history of text inputs entered by the user. */
  val textInputHistory: List<String> = listOf(),
  val acknowledgedRamWarningModels: Set<String> = setOf(),
  val configValuesUpdateTrigger: Long = 0L,
  // Updated when model is imported of an imported model is deleted.
  val modelImportingUpdateTrigger: Long = 0L,
) {
  fun isModelInitialized(model: Model): Boolean {
    return modelInitializationStatus[model.name]?.status ==
      ModelInitializationStatusType.INITIALIZED
  }

  fun isModelInitializing(model: Model): Boolean {
    return modelInitializationStatus[model.name]?.status ==
      ModelInitializationStatusType.INITIALIZING
  }
}

private val RESET_CONVERSATION_TURN_COUNT_CONFIG =
  NumberSliderConfig(
    key = ConfigKeys.RESET_CONVERSATION_TURN_COUNT,
    sliderMin = 1f,
    sliderMax = 30f,
    defaultValue = 3f,
    valueType = ValueType.INT,
  )
private val PREDEFINED_LLM_TASK_ORDER =
  listOf(
    BuiltInTaskId.LLM_ASK_IMAGE,
    BuiltInTaskId.LLM_ASK_AUDIO,
    BuiltInTaskId.LLM_CHAT,
    BuiltInTaskId.LLM_AGENT_CHAT,
    BuiltInTaskId.LLM_PROMPT_LAB,
    BuiltInTaskId.LLM_TRANSLATE,
  )

/**
 * ViewModel responsible for managing models, their download status, and initialization.
 *
 * This ViewModel handles model-related operations such as downloading, deleting, initializing, and
 * cleaning up models. It also manages the UI state for model management, including the list of
 * tasks, models, download statuses, and initialization statuses.
 */
@HiltViewModel
open class ModelManagerViewModel
@Inject
constructor(
  private val downloadRepository: DownloadRepository,
  val dataStoreRepository: DataStoreRepository,
  private val lifecycleProvider: AppLifecycleProvider,
  private val customTasks: Set<@JvmSuppressWildcards CustomTask>,
  private val systemPromptRepository: SystemPromptRepository,
  @ApplicationContext private val context: Context,
) : ViewModel() {
  private val externalFilesDir = context.getExternalFilesDir(null)
  protected val _uiState = MutableStateFlow(createEmptyUiState())
  open val uiState = _uiState.asStateFlow()

  private var _allowlistModels: MutableList<Model> = mutableListOf()

  // MainActivity.onCreate calls loadModelAllowlist() on every Activity
  // recreation (rotation, theme/font change) while this ViewModel survives.
  // Reloading rebuilt every Model object, orphaning the loaded native
  // engine on the old object (never closed) and resetting user configs;
  // re-entering chat then loaded a second engine into RAM.
  @Volatile private var allowlistLoaded = false
  @Volatile private var allowlistLoading = false
  val allowlistModels: List<Model>
    get() = _allowlistModels

  val authService = AuthorizationService(context)
  var curAccessToken: String = ""

  // Callers that asked to initialize/clean up a model while an initialization
  // was already in flight. Their callbacks used to be dropped silently, so
  // e.g. handleError's cleanup -> re-initialize chain never ran and the chat
  // stayed dead. Keyed by model name; guarded by synchronized(pendingCallbacksLock).
  private val pendingCallbacksLock = Any()
  private val pendingInitCallbacks =
    mutableMapOf<String, MutableList<Pair<() -> Unit, (String) -> Unit>>>()
  private val pendingCleanupCallbacks = mutableMapOf<String, MutableList<() -> Unit>>()
  // A force re-initialize requested while initialization was in flight (config
  // change during init). Stored so it is not lost; runs right after init ends.
  private val pendingForceReinit = mutableMapOf<String, Pair<Context, Task>>()

  // Generation of the latest download request per model. downloadModel()
  // defers the actual worker start until the engine is stopped
  // (withModelStopped), which can take seconds; cancelling (or deleting)
  // in that window only cancelled a worker that did not exist yet and set
  // the status from disk, and then the deferred action started the
  // download anyway. A cancel/delete bumps the generation so the deferred
  // start can tell it was superseded. Guarded by synchronized(downloadGenerations).
  private val downloadGenerations = mutableMapOf<String, Int>()

  private fun nextDownloadGeneration(modelName: String): Int =
    synchronized(downloadGenerations) {
      val next = (downloadGenerations[modelName] ?: 0) + 1
      downloadGenerations[modelName] = next
      next
    }

  private fun invalidatePendingDownload(modelName: String) {
    nextDownloadGeneration(modelName)
  }

  private fun isDownloadGenerationCurrent(modelName: String, generation: Int): Boolean =
    synchronized(downloadGenerations) { downloadGenerations[modelName] == generation }

  private fun drainPendingInitCallbacks(
    model: Model,
    error: String?,
  ) {
    val callbacks =
      synchronized(pendingCallbacksLock) { pendingInitCallbacks.remove(model.name) } ?: return
    for ((onDone, onError) in callbacks) {
      if (error == null) onDone() else onError(error)
    }
  }

  private fun drainPendingCleanupCallbacks(model: Model) {
    val callbacks =
      synchronized(pendingCallbacksLock) { pendingCleanupCallbacks.remove(model.name) } ?: return
    for (callback in callbacks) callback()
  }

  override fun onCleared() {
    authService.dispose()
  }

  fun getTaskById(id: String): Task? {
    return uiState.value.tasks.find { it.id == id }
  }

  fun getTasksByIds(ids: Set<String>): List<Task> {
    return uiState.value.tasks.filter { ids.contains(it.id) }
  }

  fun getCustomTaskByTaskId(id: String): CustomTask? {
    return getActiveCustomTasks().find { it.task.id == id }
  }

  fun getActiveCustomTasks(): List<CustomTask> {
    return customTasks.toList()
  }

  fun getSelectedModel(): Model? {
    return uiState.value.selectedModel
  }

  fun getModelByName(name: String): Model? {
    for (task in uiState.value.tasks) {
      for (model in task.models) {
        if (model.name == name) {
          return model
        }
      }
    }
    return null
  }

  fun getAllModels(): List<Model> {
    val allModels = mutableSetOf<Model>()
    for (task in uiState.value.tasks) {
      for (model in task.models) {
        allModels.add(model)
      }
    }
    return allModels.toList().sortedBy { it.displayName.ifEmpty { it.name } }
  }

  fun getAllDownloadedModels(): List<Model> {
    return getAllModels().filter {
      uiState.value.modelDownloadStatus[it.name]?.status == ModelDownloadStatusType.SUCCEEDED &&
        it.isLlm
    }
  }

  fun processTasks() {
    val curTasks = getActiveCustomTasks().map { it.task }
    for (task in curTasks) {
      for (model in task.models) {
        model.preProcess()
      }
      // Move the model that is best for this task to the front.
      val bestModel = task.models.find { it.bestForTaskIds.contains(task.id) }
      if (bestModel != null) {
        task.models.remove(bestModel)
        task.models.add(0, bestModel)
      }
    }
  }

  fun updateConfigValuesUpdateTrigger() {
    _uiState.update { it.copy(configValuesUpdateTrigger = System.currentTimeMillis()) }
  }

  fun selectModel(model: Model) {
    if (_uiState.value.selectedModel.name != model.name) {
      _uiState.update { it.copy(selectedModel = model) }
    }
  }

  /**
   * Runs [action] only after the model's engine is stopped. Deleting or
   * replacing the file under a running/initializing engine left the old
   * weights answering after re-download (initialization status stayed
   * INITIALIZED, so initializeModel skipped) or loaded a deleted/partial
   * file natively.
   */
  private fun withModelStopped(model: Model, action: () -> Unit) {
    if (model.instance == null && !model.initializing) {
      action()
      return
    }
    val task =
      uiState.value.tasks.firstOrNull { t -> t.models.any { it.name == model.name } }
        ?: uiState.value.tasks.firstOrNull()
    viewModelScope.launch(Dispatchers.Default) {
      if (task != null) {
        cleanupModel(context = context, task = task, model = model)
      }
      var waitedMs = 0L
      while ((model.initializing || model.instance != null) && waitedMs < 180_000L) {
        kotlinx.coroutines.delay(100)
        waitedMs += 100
        if (task != null && model.instance != null && !model.initializing) {
          cleanupModel(context = context, task = task, model = model)
        }
      }
      action()
    }
  }

  open fun downloadModel(task: Task?, model: Model) {
    val generation = nextDownloadGeneration(model.name)
    // Update status.
    setDownloadStatus(
      curModel = model,
      status = ModelDownloadStatus(status = ModelDownloadStatusType.IN_PROGRESS),
    )

    // TODO: b/494029782 - Both litertlm and aicore download and storage should be unified into a
    // model repository.
    if (model.runtimeType == RuntimeType.AICORE) {
      AICoreModelHelper.downloadModel(
        context = context,
        coroutineScope = viewModelScope,
        model = model,
        onProgress = { downloaded: Long, total: Long ->
          setDownloadStatus(
            curModel = model,
            status =
              ModelDownloadStatus(
                status = ModelDownloadStatusType.IN_PROGRESS,
                receivedBytes = downloaded,
                totalBytes = total,
              ),
          )
        },
        onDone = {
          setDownloadStatus(
            curModel = model,
            status =
              ModelDownloadStatus(
                status = ModelDownloadStatusType.SUCCEEDED,
                receivedBytes = model.sizeInBytes,
                totalBytes = model.sizeInBytes,
              ),
          )
        },
        onError = { error: String ->
          setDownloadStatus(
            curModel = model,
            status =
              ModelDownloadStatus(status = ModelDownloadStatusType.FAILED, errorMessage = error),
          )
        },
      )
      return
    }

    // Stop the engine before its file is replaced (a running/initializing
    // engine must not keep answering with old weights after re-download),
    // but do NOT delete existing model files first: the partial ".tmp" file
    // is what makes resume possible, and a previously downloaded copy must
    // survive a failed re-download/update. DownloadWorker writes to the tmp
    // file and only replaces the final file after a complete download.
    withModelStopped(model) {
      if (!isDownloadGenerationCurrent(model.name, generation)) {
        // Cancelled/deleted (or superseded by a newer download request)
        // while the engine was stopping; do not start the worker now.
        Log.d(TAG, "Download of '${model.name}' superseded before it started; skipping.")
        return@withModelStopped
      }
      downloadRepository.downloadModel(
        task = task,
        model = model,
        onStatusUpdated = this::setDownloadStatus,
      )
    }
  }

  fun cancelDownloadModel(model: Model) {
    // Also invalidate a download that is still waiting for the engine to
    // stop and has not reached the repository yet.
    invalidatePendingDownload(model.name)
    // TODO: b/494029782 - Both litertlm and aicore download and storage should be unified into a
    // model repository.
    // AICore models cannot be deleted from the download repository within the app.
    if (model.runtimeType == RuntimeType.AICORE) {
      return
    }
    downloadRepository.cancelDownloadModel(model)
    // Keep the partial ".tmp" file (resume) and any previously downloaded
    // copy; cancelling must not destroy them. Reflect what is actually on
    // disk (partially downloaded / succeeded / not downloaded) instead of
    // deleting the model.
    setDownloadStatus(curModel = model, status = getModelDownloadStatus(model = model))
  }

  fun deleteModel(model: Model, removeImportedFromModelList: Boolean = true) {
    // A download still waiting for the engine to stop must not start after
    // the delete and resurrect the model.
    invalidatePendingDownload(model.name)
    // Stop any running download first: deleting the folder under a live
    // worker let it keep writing and report success for a deleted model
    // (or resurrect the folder on the next file). Cancel via the repository
    // directly so the partial-file status refresh in cancelDownloadModel()
    // does not run against a model that is about to be deleted.
    if (model.runtimeType != RuntimeType.AICORE) {
      downloadRepository.cancelDownloadModel(model)
    }
    withModelStopped(model) {
      deleteModelFiles(model = model, removeImportedFromModelList = removeImportedFromModelList)
    }
  }

  private fun deleteModelFiles(model: Model, removeImportedFromModelList: Boolean = true) {
    // If the currently downloaded model is an updatable version, reset the model to its latest
    // version and mark it as not updatable upon deletion.
    if (model.updatable) {
      model.updatable = false
      model.latestModelFile?.let {
        model.version = it.commitHash
        model.downloadFileName = it.fileName
      }
    }

    if (model.imported) {
      deleteFilesFromImportDir(model.downloadFileName)
    } else {
      deleteDirFromExternalFilesDir(model.normalizedName)
    }

    // The engine is stopped by withModelStopped; reset initialization
    // status too, otherwise a re-downloaded model keeps answering with the
    // old weights because initializeModel sees INITIALIZED and skips.
    updateModelInitializationStatus(
      model = model,
      status = ModelInitializationStatusType.NOT_INITIALIZED,
    )

    // The download-status map is updated inside _uiState.update below, from
    // the current state: this runs on Dispatchers.Default (withModelStopped)
    // while download progress arrives on the main thread, and a map snapshot
    // taken here overwrote a concurrent SUCCEEDED/progress update (or was
    // itself overwritten, resurrecting the deleted model's status).

    // Delete model from the list if model is imported as a local model and
    // removeImportedFromModelList is
    // true.
    if (model.imported && removeImportedFromModelList) {
      for (curTask in uiState.value.tasks) {
        val index = curTask.models.indexOf(model)
        if (index >= 0) {
          curTask.models.removeAt(index)
        }
        curTask.updateTrigger.value = System.currentTimeMillis()
      }

      // Update data store atomically (see updateImportedModels): this runs
      // on Dispatchers.Default when the deleted model had a running engine,
      // while imports/metadata edits write the same list from the main
      // thread.
      dataStoreRepository.updateImportedModels { importedModels ->
        val mutable = importedModels.toMutableList()
        val importedModelIndex = mutable.indexOfFirst { it.fileName == model.name }
        if (importedModelIndex >= 0) {
          mutable.removeAt(importedModelIndex)
        }
        mutable
      }
    }
    _uiState.update { state ->
      val curModelDownloadStatus = state.modelDownloadStatus.toMutableMap()
      if (model.imported && removeImportedFromModelList) {
        curModelDownloadStatus.remove(model.name)
      } else {
        curModelDownloadStatus[model.name] =
          ModelDownloadStatus(status = ModelDownloadStatusType.NOT_DOWNLOADED)
      }
      state.copy(
        modelDownloadStatus = curModelDownloadStatus,
        tasks = state.tasks.toList(),
        modelImportingUpdateTrigger = System.currentTimeMillis(),
      )
    }
  }

  fun initializeModel(
    context: Context,
    task: Task,
    model: Model,
    force: Boolean = false,
    onDone: () -> Unit = {},
    onError: (String) -> Unit = {},
  ) {
    viewModelScope.launch(Dispatchers.Default) {
      // Decide atomically: two concurrent launches used to both pass the
      // initializing check and create two native engines, leaking one.
      val action =
        synchronized(model) {
          when {
            !force &&
              uiState.value.modelInitializationStatus[model.name]?.status ==
                ModelInitializationStatusType.INITIALIZED &&
              model.instance != null -> "already"
            model.initializing -> {
              model.cleanUpAfterInit = false
              synchronized(pendingCallbacksLock) {
                pendingInitCallbacks.getOrPut(model.name) { mutableListOf() }
                  .add(onDone to onError)
                if (force) {
                  pendingForceReinit[model.name] = context.applicationContext to task
                }
              }
              "queued"
            }
            else -> {
              model.initializing = true
              "start"
            }
          }
        }
      when (action) {
        "already" -> {
          Log.d(TAG, "Model '${model.name}' has been initialized. Skipping.")
          onDone()
          return@launch
        }
        "queued" -> {
          Log.d(TAG, "Model '${model.name}' is being initialized. Queueing callback.")
          return@launch
        }
      }

      // Clean up any previous instance before re-initializing. Keep
      // initializing=true across it so a concurrent initializeModel cannot
      // slip in between cleanup and init and create a second engine.
      cleanupModel(
        context = context,
        task = task,
        model = model,
        clearInitializing = false,
      )
      synchronized(model) {
        model.initializing = true
        model.cleanUpAfterInit = false
      }

      Log.d(TAG, "Initializing model '${model.name}'...")
      updateModelInitializationStatus(
        model = model,
        status = ModelInitializationStatusType.INITIALIZING,
      )

      val onDoneFn: (error: String) -> Unit = onDoneFn@{ error ->
        synchronized(model) { model.initializing = false }
        if (model.instance != null) {
          Log.d(TAG, "Model '${model.name}' initialized successfully")
          updateModelInitializationStatus(
            model = model,
            status = ModelInitializationStatusType.INITIALIZED,
          )
          val reinit =
            synchronized(pendingCallbacksLock) { pendingForceReinit.remove(model.name) }
          if (model.cleanUpAfterInit) {
            Log.d(TAG, "Model '${model.name}' needs cleaning up after init.")
            cleanupModel(context = context, task = task, model = model)
          } else if (reinit != null) {
            // Config changed while initializing: re-initialize with the new
            // config instead of silently keeping the old engine. Defer this
            // round's callbacks until the re-init finishes so callers do not
            // act on the stale engine.
            val queued =
              synchronized(pendingCallbacksLock) {
                pendingInitCallbacks.remove(model.name) ?: mutableListOf()
              }
            initializeModel(
              context = reinit.first,
              task = reinit.second,
              model = model,
              force = true,
              onDone = {
                onDone()
                queued.forEach { it.first() }
              },
              onError = { message ->
                onError(message)
                queued.forEach { it.second(message) }
              },
            )
            return@onDoneFn
          }
          onDone()
          drainPendingInitCallbacks(model, error = null)
        } else {
          // An empty error with no instance used to leave the status stuck
          // on INITIALIZING forever with neither callback fired.
          val message = error.ifEmpty { "Model initialization failed" }
          Log.d(TAG, "Model '${model.name}' failed to initialize: $message")
          updateModelInitializationStatus(
            model = model,
            status = ModelInitializationStatusType.ERROR,
            error = message,
          )
          synchronized(pendingCallbacksLock) { pendingForceReinit.remove(model.name) }
          drainPendingCleanupCallbacks(model)
          onError(message)
          drainPendingInitCallbacks(model, error = message)
        }
      }

      // Call the model initialization function.
      val customTask = getCustomTaskByTaskId(id = task.id)
      if (customTask == null) {
        // Used to leave initializing=true and the status stuck forever.
        onDoneFn("No task handler found for '${task.id}'")
        return@launch
      }
      try {
        val systemPrompt = SystemPromptHelper.getEffectiveSystemPrompt(systemPromptRepository, task)
        customTask.initializeModelFn(
          context = context,
          coroutineScope = viewModelScope,
          model = model,
          systemInstruction = Contents.of(systemPrompt),
          onDone = onDoneFn,
        )
      } catch (e: Throwable) {
        Log.e(TAG, "Model '${model.name}' initialization threw", e)
        onDoneFn(e.message ?: "Model initialization failed")
      }
    }
  }

  fun cleanupModel(
    context: Context,
    task: Task,
    model: Model,
    instanceToCleanUp: Any? = model.instance,
    onDone: () -> Unit = {},
    clearInitializing: Boolean = true,
  ) {
    if (instanceToCleanUp != null && instanceToCleanUp !== model.instance) {
      Log.d(TAG, "Stale cleanup request for ${model.name}. Aborting.")
      onDone()
      return
    }

    if (model.instance != null) {
      model.cleanUpAfterInit = false
      Log.d(TAG, "Cleaning up model '${model.name}'...")
      val onDoneFn: () -> Unit = {
        // Cleanup runs on whichever thread asked for it and closing the
        // native engine can block, while a force re-initialize (config
        // change / error recovery) can install a fresh instance meanwhile.
        // The entry check above cannot see that: it ran before the close.
        // Only clear state that still belongs to the instance this cleanup
        // owned, or the late callback nulls the new engine (leaking it,
        // unreachable) and flips a healthy INITIALIZED model back to
        // NOT_INITIALIZED.
        val stillOwnsInstance =
          model.instance == null || model.instance === instanceToCleanUp
        if (stillOwnsInstance) {
          model.instance = null
          if (clearInitializing) {
            synchronized(model) { model.initializing = false }
          }
          updateModelInitializationStatus(
            model = model,
            status = ModelInitializationStatusType.NOT_INITIALIZED,
          )
        }
        Log.d(TAG, "Clean up model '${model.name}' done")
        onDone()
        drainPendingCleanupCallbacks(model)
      }
      val customTask = getCustomTaskByTaskId(id = task.id)
      if (customTask == null) {
        // Still clear the instance and fire the callback; dropping it left
        // callers (e.g. error recovery) waiting forever.
        Log.w(TAG, "No task handler for '${task.id}' during cleanup of '${model.name}'")
        onDoneFn()
        return
      }
      try {
        customTask.cleanUpModelFn(
          context = context,
          coroutineScope = viewModelScope,
          model = model,
          onDone = onDoneFn,
        )
      } catch (e: Throwable) {
        Log.e(TAG, "Cleanup of '${model.name}' threw", e)
        onDoneFn()
      }
    } else if (model.initializing) {
      // When model is being initialized and we are trying to clean it up at same time, we mark it
      // to clean up and it will be cleaned up after initialization is done.
      Log.d(
        TAG,
        "Model '${model.name}' is still initializing.. Will clean up after it is done initializing",
      )
      model.cleanUpAfterInit = true
      synchronized(pendingCallbacksLock) {
        pendingCleanupCallbacks.getOrPut(model.name) { mutableListOf() }.add(onDone)
      }
    } else {
      // Nothing to clean up. The callback must still fire: handleError
      // chains re-initialization off it, and an error before init (instance
      // already null) used to dead-end the chat.
      onDone()
    }
  }

  fun setDownloadStatus(curModel: Model, status: ModelDownloadStatus) {
    // Update model download progress. Compute the new map inside update {}
    // from the current state: initialization/cleanup/delete updates run on
    // Dispatchers.Default while download callbacks arrive on the main
    // thread, and read-modify-write outside update {} let whichever wrote
    // last silently drop the other's entry change.
    // On failure/cancel keep both the partial ".tmp" file (so the next attempt can
    // resume instead of restarting a multi-GB download) and any previously
    // downloaded copy. The old code deleted externalFilesDir/<downloadFileName>,
    // which is not even the model's real path (normalizedName/<version>/...);
    // deleting the real path here would destroy resume and the previous copy.
    // Explicit deleteModel() is the only path that removes model files.

    _uiState.update { state ->
      state.copy(modelDownloadStatus = state.modelDownloadStatus + (curModel.name to status))
    }
  }

  fun setInitializationStatus(model: Model, status: ModelInitializationStatus) {
    val backend =
      model.getStringConfigValue(
        key = ConfigKeys.ACCELERATOR,
        defaultValue = Accelerator.GPU.label,
      )
    _uiState.update { state ->
      val curStatus = state.modelInitializationStatus
      if (!curStatus.containsKey(model.name)) {
        state
      } else {
        val initializedBackends = curStatus[model.name]?.initializedBackends ?: setOf()
        val newInitializedBackends =
          if (status.status == ModelInitializationStatusType.INITIALIZED) {
            initializedBackends + backend
          } else {
            initializedBackends
          }
        state.copy(
          modelInitializationStatus =
            curStatus + (model.name to status.copy(initializedBackends = newInitializedBackends))
        )
      }
    }
  }

  fun addTextInputHistory(text: String) {
    if (uiState.value.textInputHistory.indexOf(text) < 0) {
      val newHistory = uiState.value.textInputHistory.toMutableList()
      newHistory.add(0, text)
      if (newHistory.size > TEXT_INPUT_HISTORY_MAX_SIZE) {
        newHistory.removeAt(newHistory.size - 1)
      }
      _uiState.update { it.copy(textInputHistory = newHistory) }
      dataStoreRepository.saveTextInputHistory(_uiState.value.textInputHistory)
    } else {
      promoteTextInputHistoryItem(text)
    }
  }

  fun promoteTextInputHistoryItem(text: String) {
    val index = uiState.value.textInputHistory.indexOf(text)
    if (index >= 0) {
      val newHistory = uiState.value.textInputHistory.toMutableList()
      newHistory.removeAt(index)
      newHistory.add(0, text)
      _uiState.update { it.copy(textInputHistory = newHistory) }
      dataStoreRepository.saveTextInputHistory(_uiState.value.textInputHistory)
    }
  }

  fun deleteTextInputHistory(text: String) {
    val index = uiState.value.textInputHistory.indexOf(text)
    if (index >= 0) {
      val newHistory = uiState.value.textInputHistory.toMutableList()
      newHistory.removeAt(index)
      _uiState.update { it.copy(textInputHistory = newHistory) }
      dataStoreRepository.saveTextInputHistory(_uiState.value.textInputHistory)
    }
  }

  fun clearTextInputHistory() {
    _uiState.update { it.copy(textInputHistory = mutableListOf()) }
    dataStoreRepository.saveTextInputHistory(_uiState.value.textInputHistory)
  }

  fun acknowledgeRamWarning(modelName: String) {
    _uiState.update { it.copy(acknowledgedRamWarningModels = it.acknowledgedRamWarningModels + modelName) }
  }

  fun readThemeOverride(): Theme {
    return dataStoreRepository.readTheme()
  }

  fun saveThemeOverride(theme: Theme) {
    dataStoreRepository.saveTheme(theme = theme)
  }

  fun saveAiChatNamingEnabled(enabled: Boolean) {
    dataStoreRepository.saveAiChatNamingEnabled(enabled = enabled)
  }

  fun getModelUrlResponse(model: Model, accessToken: String? = null): Int {
    var connection: HttpURLConnection? = null
    try {
      val url = URL(model.url)
      connection = url.openConnection() as HttpURLConnection
      // Probe only: never download the (multi-GB) body, and never hang forever
      // on a dead network while the UI shows "checking access" with no cancel.
      connection.connectTimeout = 15_000
      connection.readTimeout = 15_000
      connection.setRequestProperty("Range", "bytes=0-0")
      if (accessToken != null && com.simorgh.data.isHuggingFaceUrl(model.url)) {
        connection.setRequestProperty("Authorization", "Bearer $accessToken")
      }
      connection.connect()

      // A 206 answer to the range probe means the file is accessible.
      val code = connection.responseCode
      return if (code == HttpURLConnection.HTTP_PARTIAL) HttpURLConnection.HTTP_OK else code
    } catch (e: Exception) {
      Log.e(TAG, "$e")
      return -1
    } finally {
      connection?.disconnect()
    }
  }

  fun addImportedLlmModel(info: ImportedModel) {
    Log.d(TAG, "adding imported llm model: $info")

    val importsDir = File(context.getExternalFilesDir(null), IMPORTS_DIR)
    if (!importsDir.exists()) {
      importsDir.mkdirs()
    }

    // Create model.
    val model = createModelFromImportedModelInfo(info = info)

    val setOfTasks =
      mutableSetOf(
        BuiltInTaskId.LLM_CHAT,
        BuiltInTaskId.LLM_ASK_IMAGE,
        BuiltInTaskId.LLM_ASK_AUDIO,
        BuiltInTaskId.LLM_PROMPT_LAB,
        BuiltInTaskId.LLM_TRANSLATE,
        BuiltInTaskId.LLM_AGENT_CHAT,
      )
    for (task in getTasksByIds(ids = setOfTasks)) {
      // Remove duplicated imported model if existed.
      val modelIndex = task.models.indexOfFirst { info.fileName == it.name && it.imported }
      if (modelIndex >= 0) {
        Log.d(TAG, "duplicated imported model found in task. Removing it first")
        val oldModel = task.models[modelIndex]
        if (oldModel.instance != null || oldModel.initializing) {
          // Re-importing over a loaded model orphaned its engine in RAM;
          // the next run loaded a second copy.
          cleanupModel(context = context, task = task, model = oldModel)
        }
        task.models.removeAt(modelIndex)
      }
      if (
        (task.id == BuiltInTaskId.LLM_ASK_IMAGE && model.llmSupportImage) ||
          (task.id == BuiltInTaskId.LLM_ASK_AUDIO && model.llmSupportAudio) ||
          (task.id == BuiltInTaskId.LLM_TRANSLATE && model.llmSupportTranslate) ||
          (task.id != BuiltInTaskId.LLM_ASK_IMAGE &&
            task.id != BuiltInTaskId.LLM_ASK_AUDIO &&
            task.id != BuiltInTaskId.LLM_TRANSLATE)
      ) {
        task.models.add(model)
      }
      task.updateTrigger.value = System.currentTimeMillis()
    }

    // Add initial status and states, computed inside update {} from the
    // current state so a concurrent initialization/download update on
    // another thread is not overwritten by a stale map snapshot.
    val initialDownloadStatus =
      if (model.url.isNotEmpty()) {
        getModelDownloadStatus(model = model)
      } else {
        ModelDownloadStatus(
          status = ModelDownloadStatusType.SUCCEEDED,
          receivedBytes = info.fileSize,
          totalBytes = info.fileSize,
        )
      }
    _uiState.update { state ->
      state.copy(
        tasks = state.tasks.toList(),
        modelDownloadStatus = state.modelDownloadStatus + (model.name to initialDownloadStatus),
        modelInitializationStatus =
          state.modelInitializationStatus +
            (model.name to
              ModelInitializationStatus(status = ModelInitializationStatusType.NOT_INITIALIZED)),
        modelImportingUpdateTrigger = System.currentTimeMillis(),
      )
    }

    // Add to data store atomically (see updateImportedModels).
    dataStoreRepository.updateImportedModels { importedModels ->
      val mutable = importedModels.toMutableList()
      val importedModelIndex = mutable.indexOfFirst { info.fileName == it.fileName }
      if (importedModelIndex >= 0) {
        Log.d(TAG, "duplicated imported model found in data store. Removing it first")
        mutable.removeAt(importedModelIndex)
      }
      mutable.add(info)
      mutable
    }
  }

  fun updateModelMetadata(modelName: String, newDisplayName: String, newTags: List<String>, newDescription: String, newSupportTranslation: Boolean) {
    Log.d(TAG, "Updating model metadata for $modelName")
    // Trim like the import dialog does: a whitespace-only display name
    // passed every ifEmpty { name } fallback in the UI, so the model
    // showed as a blank row everywhere and sorted by its spaces, with
    // the blank persisted to the DataStore. Fall back to the file name,
    // matching what import stores when the name field is left empty.
    val trimmedDisplayName = newDisplayName.trim().ifEmpty { modelName }
    val trimmedDescription = newDescription.trim()
    val supportsTranslate = newSupportTranslation || newTags.contains("translation") || newTags.contains("ترجمه")

    var foundModel: com.simorgh.data.Model? = null

    for (task in uiState.value.tasks) {
      val index = task.models.indexOfFirst { it.name == modelName }
      if (index >= 0) {
        // One shared copy for every task: creating a copy per task split
        // the model into divergent objects (config values, instance), so a
        // config change made through one task was invisible in another.
        val newModel =
          foundModel
            ?: task.models[index].copy(
              displayName = trimmedDisplayName,
              tags = newTags,
              info = trimmedDescription,
              llmSupportTranslate = supportsTranslate
            )
        task.models[index] = newModel
        task.updateTrigger.value = System.currentTimeMillis()
        foundModel = newModel
      }
    }

    // Ensure model is added to or removed from BuiltInTaskId.LLM_TRANSLATE task accordingly
    val translateTask = uiState.value.tasks.firstOrNull { it.id == com.simorgh.data.BuiltInTaskId.LLM_TRANSLATE }
    if (translateTask != null && foundModel != null) {
      val translateIndex = translateTask.models.indexOfFirst { it.name == modelName }
      if (supportsTranslate) {
        if (translateIndex < 0) {
          translateTask.models.add(foundModel)
          translateTask.updateTrigger.value = System.currentTimeMillis()
        }
      } else {
        if (translateIndex >= 0) {
          translateTask.models.removeAt(translateIndex)
          translateTask.updateTrigger.value = System.currentTimeMillis()
        }
      }
    }
    
    // Update data store atomically (see updateImportedModels), building the
    // replacement from the entry as stored at write time.
    dataStoreRepository.updateImportedModels { importedModels ->
      val mutable = importedModels.toMutableList()
      val importedModelIndex = mutable.indexOfFirst { it.fileName == modelName }
      if (importedModelIndex >= 0) {
        val oldInfo = mutable[importedModelIndex]
        val builder = oldInfo.toBuilder()
          .setDisplayName(trimmedDisplayName)
          .setDescription(trimmedDescription)
          .clearTags()
          .addAllTags(newTags)

        val llmConfigBuilder = oldInfo.llmConfig.toBuilder()
          .setSupportMobileActions(supportsTranslate)

        builder.setLlmConfig(llmConfigBuilder.build())
        mutable[importedModelIndex] = builder.build()
      }
      mutable
    }

    _uiState.update {
      it.copy(
        tasks = it.tasks.toList(),
        // The edited model may be the selected one; selectModel() refuses
        // same-name swaps, so refresh it here or chat keeps the old copy.
        selectedModel =
          if (foundModel != null && it.selectedModel.name == modelName) foundModel
          else it.selectedModel,
        modelImportingUpdateTrigger = System.currentTimeMillis()
      )
    }
  }

  fun getTokenStatusAndData(): TokenStatusAndData {
    // Try to load token data from DataStore.
    var tokenStatus = TokenStatus.NOT_STORED
    Log.d(TAG, "Reading token data from data store...")
    val tokenData = dataStoreRepository.readAccessTokenData()

    // Token exists.
    if (tokenData != null && tokenData.accessToken.isNotEmpty()) {
      Log.d(TAG, "Token exists and loaded.")

      // Check expiration (with 5-minute buffer).
      val curTs = System.currentTimeMillis()
      val expirationTs = tokenData.expiresAtMs - 5 * 60 * 1000L
      Log.d(
        TAG,
        "Checking whether token has expired or not. Current ts: $curTs, expires at: $expirationTs",
      )
      if (curTs >= expirationTs) {
        Log.d(TAG, "Token expired!")
        tokenStatus = TokenStatus.EXPIRED
      } else {
        Log.d(TAG, "Token not expired.")
        tokenStatus = TokenStatus.NOT_EXPIRED
        curAccessToken = tokenData.accessToken
      }
    } else {
      Log.d(TAG, "Token doesn't exists.")
    }

    return TokenStatusAndData(status = tokenStatus, data = tokenData)
  }

  fun getAuthorizationRequest(): AuthorizationRequest {
    return AuthorizationRequest.Builder(
        ProjectConfig.authServiceConfig,
        ProjectConfig.clientId,
        ResponseTypeValues.CODE,
        ProjectConfig.redirectUri.toUri(),
      )
      .setScope("read-repos")
      .build()
  }

  fun handleAuthResult(result: ActivityResult, onTokenRequested: (TokenRequestResult) -> Unit) {
    val dataIntent = result.data
    if (dataIntent == null) {
      onTokenRequested(
        TokenRequestResult(
          status = TokenRequestResultType.FAILED,
          errorMessage = "Empty auth result",
        )
      )
      return
    }

    val response = AuthorizationResponse.fromIntent(dataIntent)
    val exception = AuthorizationException.fromIntent(dataIntent)

    when {
      response?.authorizationCode != null -> {
        // Authorization successful, exchange the code for tokens
        var errorMessage: String? = null
        authService.performTokenRequest(response.createTokenExchangeRequest()) {
          tokenResponse,
          tokenEx ->
          if (tokenResponse != null) {
            if (tokenResponse.accessToken == null) {
              errorMessage = "Empty access token"
            } else if (tokenResponse.refreshToken == null) {
              errorMessage = "Empty refresh token"
            } else if (tokenResponse.accessTokenExpirationTime == null) {
              errorMessage = "Empty expiration time"
            } else {
              // Token exchange successful. Store the tokens securely
              Log.d(TAG, "Token exchange successful. Storing tokens...")
              saveAccessToken(
                accessToken = tokenResponse.accessToken!!,
                refreshToken = tokenResponse.refreshToken!!,
                expiresAt = tokenResponse.accessTokenExpirationTime!!,
              )
              curAccessToken = tokenResponse.accessToken!!
              Log.d(TAG, "Token successfully saved.")
            }
          } else if (tokenEx != null) {
            errorMessage = "Token exchange failed: ${tokenEx.message}"
          } else {
            errorMessage = "Token exchange failed"
          }
          if (errorMessage == null) {
            onTokenRequested(TokenRequestResult(status = TokenRequestResultType.SUCCEEDED))
          } else {
            onTokenRequested(
              TokenRequestResult(
                status = TokenRequestResultType.FAILED,
                errorMessage = errorMessage,
              )
            )
          }
        }
      }

      exception != null -> {
        onTokenRequested(
          TokenRequestResult(
            status =
              if (exception.message == "User cancelled flow") TokenRequestResultType.USER_CANCELLED
              else TokenRequestResultType.FAILED,
            errorMessage = exception.message,
          )
        )
      }

      else -> {
        onTokenRequested(TokenRequestResult(status = TokenRequestResultType.USER_CANCELLED))
      }
    }
  }

  fun saveAccessToken(accessToken: String, refreshToken: String, expiresAt: Long) {
    dataStoreRepository.saveAccessTokenData(
      accessToken = accessToken,
      refreshToken = refreshToken,
      expiresAt = expiresAt,
    )
  }

  fun clearAccessToken() {
    dataStoreRepository.clearAccessTokenData()
  }

  // TODO: b/494029782 - Both litertlm and aicore download and storage should be unified into a
  // model repository.
  private fun checkAICoreModelStatuses() {
    viewModelScope.launch(Dispatchers.Main) {
      val aicoreModels =
        uiState.value.tasks
          .flatMap { it.models }
          .filter { it.runtimeType == RuntimeType.AICORE }
          .distinctBy { it.name }

      // Proactively attempt AICore model download upon app startup.
      for (model in aicoreModels) {
        downloadModel(task = null, model = model)
      }
    }
  }

  private fun processPendingDownloads() {
    // Cancel all pending downloads for the retrieved models.
    downloadRepository.cancelAll {
      Log.d(TAG, "All workers are cancelled.")

      viewModelScope.launch(Dispatchers.Main) {
        val checkedModelNames = mutableSetOf<String>()
        val tokenStatusAndData = getTokenStatusAndData()
        for (task in uiState.value.tasks) {
          for (model in task.models) {
            if (checkedModelNames.contains(model.name)) {
              continue
            }

            // Start download for partially downloaded models.
            val downloadStatus = uiState.value.modelDownloadStatus[model.name]?.status
            if (downloadStatus == ModelDownloadStatusType.PARTIALLY_DOWNLOADED) {
              // Only attach the HF token for huggingface.co itself; an imported
              // model can point at any URL and must not receive the token.
              model.accessToken =
                if (
                  tokenStatusAndData.status == TokenStatus.NOT_EXPIRED &&
                    tokenStatusAndData.data != null &&
                    com.simorgh.data.isHuggingFaceUrl(model.url)
                ) {
                  tokenStatusAndData.data.accessToken
                } else {
                  null
                }
              Log.d(TAG, "Sending a new download request for '${model.name}'")
              downloadRepository.downloadModel(
                task = task,
                model = model,
                onStatusUpdated = this@ModelManagerViewModel::setDownloadStatus,
              )
            }

            checkedModelNames.add(model.name)
          }
        }
      }
    }
  }

  fun loadModelAllowlist() {
    synchronized(this) {
      if (allowlistLoaded || allowlistLoading) {
        Log.d(TAG, "Model allowlist already loaded/loading. Skipping reload.")
        return
      }
      allowlistLoading = true
    }
    _uiState.update { it.copy(loadingModelAllowlist = true, loadingModelAllowlistError = "") }

    viewModelScope.launch(Dispatchers.IO) {
      try {
        _allowlistModels.clear()
        
        Log.d(TAG, "Loading model allowlist from local assets...")
        var modelAllowlist: ModelAllowlist? = readModelAllowlistFromAssets()
        
        if (modelAllowlist == null) {
            modelAllowlist = readModelAllowlistFromDisk()
        }

        if (modelAllowlist == null) {
          Log.e(TAG, "No allowlist found!")
          allowlistLoading = false
          _uiState.update { it.copy(loadingModelAllowlist = false, loadingModelAllowlistError = "Offline list missing") }
          return@launch
        }

        val curTasks = getActiveCustomTasks().map { it.task }
        for (task in curTasks) {
          task.models.clear()
        }
        val nameToModel = mutableMapOf<String, Model>()
        
        for (allowedModel in modelAllowlist.models) {
          if (allowedModel.disabled == true) continue
          
          try {
              val model = allowedModel.toModel()
              _allowlistModels.add(model)
              nameToModel[model.name] = model
              for (taskType in allowedModel.taskTypes) {
                val task = curTasks.find { it.id == taskType }
                task?.models?.add(model)
              }
          } catch (e: Exception) {
              Log.e(TAG, "Error processing model ${allowedModel.name}", e)
          }
        }

        processTasks()

        val uiStateUpdate = createUiState()
        _uiState.update {
          uiStateUpdate.copy(
              loadingModelAllowlist = false,
              tasks = curTasks,
              tasksByCategory = groupTasksByCategory(),
          )
        }
        
        processPendingDownloads()
        checkAICoreModelStatuses()
        allowlistLoaded = true
        allowlistLoading = false

      } catch (e: Exception) {
        allowlistLoading = false
        Log.e(TAG, "Fatal error in loadModelAllowlist", e)
        _uiState.update { it.copy(loadingModelAllowlist = false, loadingModelAllowlistError = e.message ?: "Unknown Error") }
      }
    }
  }

  fun clearLoadModelAllowlistError() {
    // Only clear the error. Rebuilding UI state here re-added imported
    // models to task lists (duplicates), reset initialization status and
    // user configs via preProcess(), and orphaned any loaded engine.
    _uiState.update {
      it.copy(loadingModelAllowlist = false, loadingModelAllowlistError = "")
    }
  }

  fun setAppInForeground(foreground: Boolean) {
    lifecycleProvider.isAppInForeground = foreground
  }

  private fun saveModelAllowlistToDisk(modelAllowlistContent: String) {
    try {
      Log.d(TAG, "Saving model allowlist to disk...")
      val file = File(externalFilesDir, MODEL_ALLOWLIST_FILENAME)
      file.writeText(modelAllowlistContent)
      Log.d(TAG, "Done: saving model allowlist to disk.")
    } catch (e: Exception) {
      Log.e(TAG, "failed to write model allowlist to disk", e)
    }
  }

  private fun readModelAllowlistFromDisk(
    fileName: String = MODEL_ALLOWLIST_FILENAME
  ): ModelAllowlist? {
    try {
      Log.d(TAG, "Reading model allowlist from disk: $fileName")
      val baseDir =
        if (fileName == MODEL_ALLOWLIST_TEST_FILENAME) File("/data/local/tmp") else externalFilesDir
      val file = File(baseDir, fileName)
      if (file.exists()) {
        val content = file.readText()
        Log.d(TAG, "Model allowlist content from local file: $content")

        val gson = Gson()
        return gson.fromJson(content, ModelAllowlist::class.java)
      }
    } catch (e: Exception) {
      Log.e(TAG, "failed to read model allowlist from disk", e)
      return null
    }

    return null
  }

  private fun readModelAllowlistFromAssets(): ModelAllowlist? {
    try {
      Log.d(TAG, "Reading model allowlist from assets: $MODEL_ALLOWLIST_FILENAME")
      val content =
        context.assets.open(MODEL_ALLOWLIST_FILENAME).bufferedReader().use { it.readText() }

      val gson = Gson()
      return gson.fromJson(content, ModelAllowlist::class.java)
    } catch (e: Exception) {
      Log.e(TAG, "failed to read model allowlist from assets", e)
      return null
    }
  }

  /**
   * Path of the partial-download tmp file, mirroring DownloadWorker.
   *
   * Model.getPath() cannot be used here: for zip models it returns the
   * unzipped directory and ignores the fileName argument, so a partial
   * zip download was never seen as resumable (the unzip dir does not
   * exist yet) and, after a crashed unzip, the directory itself was
   * measured as the received bytes.
   */
  private fun tmpDownloadFile(model: Model): File {
    val tmpFileName = "${model.downloadFileName}.$TMP_FILE_EXT"
    val relativePath =
      when {
        model.imported -> listOf(IMPORTS_DIR, tmpFileName)
        model.localFileRelativeDirPathOverride.isNotEmpty() ->
          listOf(model.localFileRelativeDirPathOverride, tmpFileName)
        else -> listOf(model.normalizedName, model.version, tmpFileName)
      }
    return File(externalFilesDir, relativePath.joinToString(File.separator))
  }

  private fun isModelPartiallyDownloaded(model: Model): Boolean {
    if (model.localModelFilePathOverride.isNotEmpty()) {
      return false
    }

    // A model is partially downloaded when a non-empty tmp file exists.
    val tmpFile = tmpDownloadFile(model)
    return tmpFile.exists() && tmpFile.length() > 0
  }

  private fun createEmptyUiState(): ModelManagerUiState {
    return ModelManagerUiState(
      tasks = listOf(),
      tasksByCategory = mapOf(),
      modelDownloadStatus = mapOf(),
      modelInitializationStatus = mapOf(),
    )
  }

  private fun createUiState(): ModelManagerUiState {
    val modelDownloadStatus: MutableMap<String, ModelDownloadStatus> = mutableMapOf()
    val modelInstances: MutableMap<String, ModelInitializationStatus> = mutableMapOf()
    val tasks: MutableMap<String, Task> = mutableMapOf()
    val checkedModelNames = mutableSetOf<String>()
    for (customTask in getActiveCustomTasks()) {
      val task = customTask.task
      tasks.put(key = task.id, value = task)
      for (model in task.models) {
        if (checkedModelNames.contains(model.name)) {
          continue
        }
        modelDownloadStatus[model.name] = getModelDownloadStatus(model = model)
        modelInstances[model.name] =
          ModelInitializationStatus(status = ModelInitializationStatusType.NOT_INITIALIZED)
        checkedModelNames.add(model.name)
      }
    }

    // Load imported models.
    for (importedModel in dataStoreRepository.readImportedModels()) {
      Log.d(TAG, "stored imported model: $importedModel")

      // Create model.
      val model = createModelFromImportedModelInfo(info = importedModel)

      // Add to task.
      tasks.get(key = BuiltInTaskId.LLM_CHAT)?.models?.add(model)
      tasks.get(key = BuiltInTaskId.LLM_PROMPT_LAB)?.models?.add(model)
      tasks.get(key = BuiltInTaskId.LLM_AGENT_CHAT)?.models?.add(model)
      if (model.llmSupportImage) {
        tasks.get(key = BuiltInTaskId.LLM_ASK_IMAGE)?.models?.add(model)
      }
      if (model.llmSupportAudio) {
        tasks.get(key = BuiltInTaskId.LLM_ASK_AUDIO)?.models?.add(model)
      }
      if (model.llmSupportTranslate) {
        tasks.get(key = BuiltInTaskId.LLM_TRANSLATE)?.models?.add(model)
      }

      // Update status.
      if (model.url.isNotEmpty()) {
        modelDownloadStatus[model.name] = getModelDownloadStatus(model = model)
      } else {
        modelDownloadStatus[model.name] =
          ModelDownloadStatus(
            status = ModelDownloadStatusType.SUCCEEDED,
            receivedBytes = importedModel.fileSize,
            totalBytes = importedModel.fileSize,
          )
      }
    }

    val textInputHistory = dataStoreRepository.readTextInputHistory()
    Log.d(TAG, "text input history: $textInputHistory")

    Log.d(TAG, "model download status: $modelDownloadStatus")
    return ModelManagerUiState(
      tasks = getActiveCustomTasks().map { it.task }.toList(),
      tasksByCategory = mapOf(),
      modelDownloadStatus = modelDownloadStatus,
      modelInitializationStatus = modelInstances,
      textInputHistory = textInputHistory,
    )
  }

  private fun createModelFromImportedModelInfo(info: ImportedModel): Model {
    val accelerators: MutableList<Accelerator> =
      info.llmConfig.compatibleAcceleratorsList
        .mapNotNull { acceleratorLabel ->
          when (acceleratorLabel.trim()) {
            Accelerator.GPU.label -> Accelerator.GPU
            Accelerator.CPU.label -> Accelerator.CPU
            Accelerator.NPU.label -> Accelerator.NPU
            else -> null // Ignore unknown accelerator labels
          }
        }
        .toMutableList()
    val llmMaxToken = info.llmConfig.defaultMaxTokens
    val llmSupportImage = info.llmConfig.supportImage
    val llmSupportAudio = info.llmConfig.supportAudio
    val llmSupportTranslate = info.llmConfig.supportMobileActions
    val llmSupportThinking = info.llmConfig.supportThinking
    val llmSupportSpeculativeDecoding = info.llmConfig.supportSpeculativeDecoding
    val llmSupportEnglishOnly = info.llmConfig.supportEnglishOnly
    val configs: MutableList<Config> =
      createLlmChatConfigs(
          defaultMaxToken = llmMaxToken,
          defaultTopK = info.llmConfig.defaultTopk,
          defaultTopP = info.llmConfig.defaultTopp,
          defaultTemperature = info.llmConfig.defaultTemperature,
          accelerators = accelerators,
          supportThinking = llmSupportThinking,
          supportSpeculativeDecoding = llmSupportSpeculativeDecoding,
        )
        .toMutableList()
    val capabilities: MutableList<ModelCapability> = mutableListOf()
    val capabilityToTaskTypes: MutableMap<ModelCapability, List<String>> = mutableMapOf()
    if (llmSupportThinking) {
      capabilities.add(ModelCapability.LLM_THINKING)
      capabilityToTaskTypes[ModelCapability.LLM_THINKING] =
        listOf(
          BuiltInTaskId.LLM_CHAT,
          BuiltInTaskId.LLM_ASK_IMAGE,
          BuiltInTaskId.LLM_ASK_AUDIO,
        )
    }
    if (llmSupportSpeculativeDecoding) {
      capabilities.add(ModelCapability.SPECULATIVE_DECODING)
      capabilityToTaskTypes[ModelCapability.SPECULATIVE_DECODING] =
        listOf(
          BuiltInTaskId.LLM_CHAT,
          BuiltInTaskId.LLM_ASK_IMAGE,
          BuiltInTaskId.LLM_ASK_AUDIO,
          BuiltInTaskId.LLM_PROMPT_LAB,
        )
    }
    val model =
      Model(
        name = info.fileName,
        displayName = info.displayName.ifEmpty { info.fileName },
        info = info.description,
        tags = info.tagsList.toList(),
        url = info.url,
        configs = configs,
        sizeInBytes = info.fileSize,
        downloadFileName = info.fileName,
        showBenchmarkButton = false,
        showRunAgainButton = false,
        imported = true,
        llmSupportImage = llmSupportImage,
        llmSupportAudio = llmSupportAudio,
        llmSupportTranslate = llmSupportTranslate,
        llmSupportEnglishOnly = llmSupportEnglishOnly,
        capabilities = capabilities.toList(),
        capabilityToTaskTypes = capabilityToTaskTypes.toMap(),
        llmMaxToken = llmMaxToken,
        accelerators = accelerators,
        // We assume all imported models are LLM for now.
        isLlm = true,
        runtimeType = RuntimeType.LITERT_LM,
      )
    model.preProcess()

    return model
  }

  private fun groupTasksByCategory(): Map<String, List<Task>> {
    val tasks = getActiveCustomTasks().map { it.task }

    val groupedTasks = tasks.groupBy { it.category.id }
    val groupedSortedTasks: MutableMap<String, List<Task>> = mutableMapOf()
    // Sort the tasks in categories by pre-defined order. Sort other tasks by label.
    for (categoryId in groupedTasks.keys) {
      val sortedTasks =
        groupedTasks[categoryId]!!.sortedWith { a, b ->
          if (categoryId == Category.LLM.id) {
            val order: List<String> =
              when (categoryId) {
                Category.LLM.id -> PREDEFINED_LLM_TASK_ORDER
                else -> listOf()
              }
            val indexA = order.indexOf(a.id)
            val indexB = order.indexOf(b.id)
            if (indexA != -1 && indexB != -1) {
              indexA.compareTo(indexB)
            } else if (indexA != -1) {
              -1
            } else if (indexB != -1) {
              1
            } else {
              // Neither task is in the pre-defined order: sort by label,
              // like the other categories. This used to look the tasks up
              // in a map keyed by category id (categoryMap[a.id]!!), which
              // is always null for a task id, so adding any LLM task
              // outside PREDEFINED_LLM_TASK_ORDER crashed the home load.
              a.label.compareTo(b.label)
            }
          } else {
            a.label.compareTo(b.label)
          }
        }
      for ((index, task) in sortedTasks.withIndex()) {
        task.index = index
      }
      groupedSortedTasks[categoryId] = sortedTasks
    }

    return groupedSortedTasks
  }

  /**
   * Retrieves the download status of a model.
   *
   * This function determines the download status of a given model by checking if it's fully
   * downloaded, partially downloaded, or not downloaded at all. It also retrieves the received and
   * total bytes for partially downloaded models.
   */
  private fun getModelDownloadStatus(model: Model): ModelDownloadStatus {
    Log.d(TAG, "Checking model ${model.name} download status...")

    if (model.localFileRelativeDirPathOverride.isNotEmpty()) {
      Log.d(TAG, "Model has localFileRelativeDirPathOverride set. Set status to SUCCEEDED")
      return ModelDownloadStatus(
        status = ModelDownloadStatusType.SUCCEEDED,
        receivedBytes = 0,
        totalBytes = 0,
      )
    }

    var status = ModelDownloadStatusType.NOT_DOWNLOADED
    var receivedBytes = 0L
    var totalBytes = 0L

    // Fully downloaded wins over a leftover ".tmp" file: a stale partial next
    // to a complete model must not trigger a pointless auto-resume.
    if (isModelDownloaded(model = model)) {
      status = ModelDownloadStatusType.SUCCEEDED
      Log.d(TAG, "${model.name} has been downloaded.")
    }
    // Partially downloaded.
    else if (isModelPartiallyDownloaded(model = model)) {
      status = ModelDownloadStatusType.PARTIALLY_DOWNLOADED
      val tmpFile = tmpDownloadFile(model)
      receivedBytes = tmpFile.length()
      totalBytes = model.totalBytes
      Log.d(TAG, "${model.name} is partially downloaded. $receivedBytes/$totalBytes")
    }
    // Not downloaded.
    else {
      Log.d(TAG, "${model.name} has not been downloaded.")
    }

    return ModelDownloadStatus(
      status = status,
      receivedBytes = receivedBytes,
      totalBytes = totalBytes,
    )
  }

  private fun isFileInExternalFilesDir(fileName: String): Boolean {
    if (externalFilesDir != null) {
      val file = File(externalFilesDir, fileName)
      return file.exists()
    } else {
      return false
    }
  }

  private fun isFileInDataLocalTmpDir(fileName: String): Boolean {
    val file = File("/data/local/tmp", fileName)
    return file.exists()
  }

  private fun deleteFileFromExternalFilesDir(fileName: String) {
    if (isFileInExternalFilesDir(fileName)) {
      val file = File(externalFilesDir, fileName)
      file.delete()
    }
  }

  /**
   * Deletes an imported model file and its partial-download temp file from the imports
   * directory.
   *
   * This used to delete every file whose absolute path started with the model file name as a
   * prefix, so deleting "a.task" also deleted a different imported model named e.g.
   * "a.task2.task", and an empty file name would have wiped the whole imports directory. Only
   * the exact file and its exact ".$TMP_FILE_EXT" sibling are removed now, and the canonical
   * path must stay directly inside the imports directory (a file name containing "../" from a
   * stored/imported record must not delete files elsewhere).
   */
  private fun deleteFilesFromImportDir(fileName: String) {
    if (fileName.isBlank()) return
    val dir = context.getExternalFilesDir(null) ?: return
    val importsDir = File(dir, IMPORTS_DIR)
    val importsCanonicalPath = importsDir.canonicalPath

    for (name in listOf(fileName, "$fileName.$TMP_FILE_EXT")) {
      val file = File(importsDir, name)
      if (file.canonicalFile.parent != importsCanonicalPath) {
        Log.w(TAG, "Refusing to delete file outside imports dir: $name")
        continue
      }
      if (file.isFile) {
        Log.d(TAG, "Deleting file: ${file.name}")
        file.delete()
      }
    }
  }

  private fun deleteDirFromExternalFilesDir(dir: String) {
    if (isFileInExternalFilesDir(dir)) {
      val file = File(externalFilesDir, dir)
      file.deleteRecursively()
    }
  }

  private fun updateModelInitializationStatus(
    model: Model,
    status: ModelInitializationStatusType,
    error: String = "",
  ) {
    val backend =
      model.getStringConfigValue(key = ConfigKeys.ACCELERATOR, defaultValue = Accelerator.GPU.label)
    // Compute inside update {} from the current state: initialize/cleanup
    // run on Dispatchers.Default for different models concurrently, and a
    // snapshot taken outside update {} lost the other model's status change
    // (e.g. INITIALIZED reverted to NOT_INITIALIZED, so the next open tore
    // down and re-created the engine).
    _uiState.update { state ->
      val initializedBackends =
        state.modelInitializationStatus[model.name]?.initializedBackends ?: setOf()
      val newInitializedBackends =
        if (status == ModelInitializationStatusType.INITIALIZED) {
          initializedBackends + backend
        } else {
          initializedBackends
        }
      state.copy(
        modelInitializationStatus =
          state.modelInitializationStatus +
            (model.name to
              ModelInitializationStatus(
                status = status,
                error = error,
                initializedBackends = newInitializedBackends,
              ))
      )
    }
  }

  fun isModelDownloaded(model: Model): Boolean {
    model.updatable = false
    // First, check if the model with the current (latest) version has been downloaded.
    if (checkIfModelDownloaded(model, model.version)) return true

    // If not, check if any updatable model file (previous version) has been downloaded.
    for (updatableFile in model.updatableModelFiles) {
      if (updatableFile.commitHash.isEmpty()) continue
      if (checkIfModelDownloaded(model, updatableFile.commitHash, updatableFile.fileName)) {
        // If an updatable version is found on the device, update the model's version and file name
        // to match the downloaded one, and mark it as updatable.
        model.version = updatableFile.commitHash
        model.downloadFileName = updatableFile.fileName
        model.updatable = true
        return true
      }
    }

    return false
  }

  private fun checkIfModelDownloaded(
    model: Model,
    version: String,
    fileName: String = model.downloadFileName,
  ): Boolean {
    val modelRelativePath =
      if (model.imported) {
        listOf(IMPORTS_DIR, fileName).joinToString(File.separator)
      } else {
        listOf(model.normalizedName, version, fileName).joinToString(File.separator)
      }
    val downloadedFile =
      when {
        fileName.isEmpty() -> null
        model.localModelFilePathOverride.isNotEmpty() -> File(model.localModelFilePathOverride)
        externalFilesDir != null -> File(externalFilesDir, modelRelativePath)
        else -> null
      }
    // Existence alone marked truncated/corrupt files as downloaded forever:
    // initialization then failed natively and no re-download was offered.
    // For the current version, require a plausible size and extra files.
    // The size check uses a 90% floor, not exact equality: catalog sizes
    // for the gated models are still rounded (only the public ones are
    // pinned exactly), so an exact check would mark a healthy gated
    // download as not downloaded.
    val isCurrentVersion = version == model.version && fileName == model.downloadFileName
    val downloadedFileOk =
      downloadedFile != null &&
        downloadedFile.isFile &&
        downloadedFile.length() > 0L &&
        (!isCurrentVersion ||
          model.sizeInBytes <= 0 ||
          model.isZip ||
          downloadedFile.length() >= model.sizeInBytes * 9 / 10)

    // Extra data files are part of the model; a missing one means the
    // download never finished even if the main file is present.
    val extraFilesOk =
      model.imported ||
        externalFilesDir == null ||
        model.extraDataFiles.all { extra ->
          val extraFile =
            File(
              externalFilesDir,
              listOf(model.normalizedName, version, extra.downloadFileName)
                .joinToString(File.separator),
            )
          extraFile.isFile &&
            extraFile.length() > 0L &&
            (!isCurrentVersion ||
              extra.sizeInBytes <= 0 ||
              extraFile.length() >= extra.sizeInBytes * 9 / 10)
        }

    // The unzip target dir is created before extraction starts, so its mere
    // existence also matches a crashed/interrupted unzip. Require content.
    val unzippedDirectoryOk =
      model.isZip &&
        model.unzipDir.isNotEmpty() &&
        externalFilesDir != null &&
        File(
            externalFilesDir,
            listOf(model.normalizedName, version, model.unzipDir).joinToString(File.separator),
          )
          .let { dir ->
            dir.isDirectory &&
              dir.walkTopDown().any { it.isFile && it.length() > 0L }
          }

    return (downloadedFileOk || unzippedDirectoryOk) && extraFilesOk
  }
}

private fun getAllowlistUrl(version: String): String {
  return "$ALLOWLIST_BASE_URL/${version}.json"
}

