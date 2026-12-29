package com.simorgh.runtime.aicore

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.simorgh.common.cleanUpMediapipeTaskErrorMessage
import com.simorgh.data.AICoreModelPreference
import com.simorgh.data.AICoreModelReleaseStage
import com.simorgh.data.ConfigKeys
import com.simorgh.data.DEFAULT_MAX_OUTPUT_TOKEN
import com.simorgh.data.DEFAULT_TEMPERATURE
import com.simorgh.data.DEFAULT_TOPK
import com.simorgh.data.Model
import com.simorgh.runtime.CleanUpListener
import com.simorgh.runtime.LlmModelHelper
import com.simorgh.runtime.ResultListener
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.Role
import com.google.ai.edge.litertlm.ToolProvider
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ModelPreference
import com.google.mlkit.genai.prompt.ModelReleaseStage
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val TAG = "AICoreModelHelper"
private const val MAX_HISTORY_MESSAGES = 20

data class AICoreChatMessage(val isUser: Boolean, val text: String)

data class AICoreModelInstance(
  val generativeModel: GenerativeModel,
  val chatHistory: MutableList<AICoreChatMessage> = mutableListOf(),
  var inferenceJob: kotlinx.coroutines.Job? = null,
)

object AICoreModelHelper : LlmModelHelper {

  private val cleanUpListeners: MutableMap<String, CleanUpListener> = mutableMapOf()

  override fun initialize(
    context: Context,
    model: Model,
    taskId: String,
    supportImage: Boolean,
    supportAudio: Boolean,
    onDone: (String) -> Unit,
    systemInstruction: Contents?,
    tools: List<ToolProvider>,
    enableConversationConstrainedDecoding: Boolean,
    coroutineScope: CoroutineScope?,
  ) {
    // AICore model helper requires a coroutine scope
    if (coroutineScope == null) {
      Log.e(TAG, "CoroutineScope is required for AICoreModelHelper")
      onDone("Initialization failed: CoroutineScope is null")
      return
    }
    val generativeModel = getGenerativeModel(model)

    coroutineScope.launch {
      try {
        val status = generativeModel.checkStatus()
        when (status) {
          FeatureStatus.AVAILABLE -> {
            generativeModel.warmup()
            updateTokenLimit(model, generativeModel)
            model.instance = AICoreModelInstance(generativeModel)
            onDone("Feature is available")
          }
          FeatureStatus.DOWNLOADABLE,
          FeatureStatus.DOWNLOADING -> {
            generativeModel.download().collect { downloadStatus ->
              when (downloadStatus) {
                is DownloadStatus.DownloadStarted -> {
                  // Not onDone: the caller treats a non-empty message with no instance as
                  // an initialization ERROR, so reporting progress there flashed an error
                  // state (and cleared `initializing`) for the whole download.
                  Log.d(TAG, "Downloading (${downloadStatus.bytesToDownload} bytes)")
                }
                is DownloadStatus.DownloadProgress -> {
                  Log.d(TAG, "Downloading (${downloadStatus.totalBytesDownloaded} bytes)")
                }
                is DownloadStatus.DownloadFailed -> {
                  onDone("Download failed: ${downloadStatus.e.message}")
                }
                is DownloadStatus.DownloadCompleted -> {
                  generativeModel.warmup()
                  updateTokenLimit(model, generativeModel)
                  model.instance = AICoreModelInstance(generativeModel)
                  onDone("Download completed")
                }
              }
            }
          }
          FeatureStatus.UNAVAILABLE -> {
            logAICoreAccessDetails(context)
            onDone("Feature is unavailable on this device.")
          }
          else -> {
            onDone("Unknown feature status: $status")
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Initialization failed", e)
        onDone(cleanUpMediapipeTaskErrorMessage(e.message ?: "Unknown error"))
      }
    }
  }

  fun downloadModel(
    context: Context,
    coroutineScope: CoroutineScope,
    model: Model,
    onProgress: (Long, Long) -> Unit,
    onDone: () -> Unit,
    onError: (String) -> Unit,
  ) {
    val generativeModel = getGenerativeModel(model)

    coroutineScope.launch {
      try {
        val status = generativeModel.checkStatus()
        when (status) {
          FeatureStatus.AVAILABLE -> {
            onDone()
          }
          FeatureStatus.DOWNLOADABLE,
          FeatureStatus.DOWNLOADING -> {
            var totalBytesToDownload = model.sizeInBytes
            generativeModel.download().collect { downloadStatus ->
              when (downloadStatus) {
                is DownloadStatus.DownloadStarted -> {
                  totalBytesToDownload = downloadStatus.bytesToDownload
                  onProgress(0L, totalBytesToDownload)
                }
                is DownloadStatus.DownloadProgress -> {
                  onProgress(downloadStatus.totalBytesDownloaded, totalBytesToDownload)
                }
                is DownloadStatus.DownloadFailed -> {
                  onError(downloadStatus.e.message ?: "Unknown download error")
                }
                is DownloadStatus.DownloadCompleted -> {
                  onDone()
                }
              }
            }
          }
          FeatureStatus.UNAVAILABLE -> {
            logAICoreAccessDetails(context)
            onError("AICore model is unavailable on this device.")
          }
          else -> {
            onError("Unknown feature status: $status")
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Download failed", e)
        onError(cleanUpMediapipeTaskErrorMessage(e.message ?: "Unknown error"))
      }
    }
  }

  suspend fun isModelDownloaded(model: Model): Boolean {
    val generativeModel = getGenerativeModel(model)

    return try {
      generativeModel.checkStatus() == FeatureStatus.AVAILABLE
    } catch (e: Exception) {
      Log.e(TAG, "Failed to check AICore model status", e)
      false
    }
  }

  override fun resetConversation(
    model: Model,
    supportImage: Boolean,
    supportAudio: Boolean,
    systemInstruction: Contents?,
    tools: List<ToolProvider>,
    enableConversationConstrainedDecoding: Boolean,
    initialMessages: List<Message>,
  ) {
    Log.d(TAG, "Resetting conversation for model '${model.name}'")
    val instance = model.instance as? AICoreModelInstance ?: return
    // An in-flight inference would otherwise append its (pre-reset) exchange to the cleared
    // history on completion and resurrect the context the user just reset.
    instance.inferenceJob?.cancel()
    instance.chatHistory.clear()
    for (msg in initialMessages) {
      instance.chatHistory.add(
        AICoreChatMessage(isUser = (msg.role == Role.USER), text = msg.contents.toString())
      )
    }
    Log.d(TAG, "Resetting done")
  }

  override fun cleanUp(model: Model, onDone: () -> Unit) {
    val instance = model.instance as? AICoreModelInstance

    if (instance != null) {
      instance.inferenceJob?.cancel()
      try {
        instance.generativeModel.close()
      } catch (e: Exception) {
        Log.e(TAG, "Failed to close the engine: ${e.message}")
      }
    }

    // Only the cleanup that still owns the installed instance may fire
    // the registered listener: a stale cleanup removing it would invoke
    // the new session's listener (switching off its in-progress flags)
    // and leave the new session with none.
    if (model.instance === instance) {
      val onCleanUp = cleanUpListeners.remove(model.name)
      if (onCleanUp != null) {
        onCleanUp()
      }
    }
    // Same stale-cleanup guard as the LiteRT helper: a fresh instance
    // installed during this close must not be nulled by it.
    if (model.instance === instance) {
      model.instance = null
    }

    // Mitigation of OOM relies on the JVM GC now that references are cleared.
    onDone()
    Log.d(TAG, "Clean up done.")
  }

  override fun stopResponse(model: Model) {
    val instance = model.instance as? AICoreModelInstance ?: return
    instance.inferenceJob?.cancel()
  }

  override fun runInference(
    model: Model,
    input: String,
    resultListener: ResultListener,
    cleanUpListener: CleanUpListener,
    onError: (message: String) -> Unit,
    images: List<Bitmap>,
    audioClips: List<ByteArray>,
    coroutineScope: CoroutineScope?,
    extraContext: Map<String, String>?,
  ) {
    val instance = model.instance as? AICoreModelInstance
    if (instance == null) {
      onError("AICore model instance is not initialized.")
      return
    }
    if (coroutineScope == null) {
      Log.e(TAG, "CoroutineScope is required for AICoreModelHelper inference")
      onError("Inference failed: CoroutineScope is null")
      return
    }

    // Always refresh: keeping the first listener forever meant cleanUp invoked a stale
    // closure from an earlier chat session instead of the current one.
    cleanUpListeners[model.name] = cleanUpListener

    // Audio was silently dropped and only the first image sent, with no
    // signal to the user. Fail explicitly instead of answering as if the
    // attachment was heard/seen.
    if (audioClips.isNotEmpty()) {
      onError("Audio input is not supported by this model.")
      return
    }
    if (images.size > 1) {
      Log.w(TAG, "AICore supports one image per request; sending the first of ${images.size}")
    }

    val prompt = formatChatPrompt(instance.chatHistory, input)

    val temperature =
      // Clamp the temperature to the range of [0.0, 1.0] in accordance with the ML Kit API.
      model
        .getFloatConfigValue(key = ConfigKeys.TEMPERATURE, defaultValue = DEFAULT_TEMPERATURE)
        .coerceIn(0.0f, 1.0f)
    val topK = model.getIntConfigValue(key = ConfigKeys.TOPK, defaultValue = DEFAULT_TOPK)
    val maxOutputTokens =
      model.getIntConfigValue(
        key = ConfigKeys.MAX_OUTPUT_TOKENS,
        defaultValue = DEFAULT_MAX_OUTPUT_TOKEN,
      )

    instance.inferenceJob?.cancel()

    instance.inferenceJob = coroutineScope.launch {
      executeRunInference(
        instance = instance,
        prompt = prompt,
        temperature = temperature,
        topK = topK,
        maxOutputTokens = maxOutputTokens,
        images = images,
        input = input,
        resultListener = resultListener,
        onError = onError,
      )
    }
  }

  private suspend fun executeRunInference(
    instance: AICoreModelInstance,
    prompt: String,
    temperature: Float,
    topK: Int,
    maxOutputTokens: Int,
    images: List<Bitmap>,
    input: String,
    resultListener: ResultListener,
    onError: (message: String) -> Unit,
  ) {
    try {
      val request =
        if (images.isNotEmpty()) {
          // ML Kit GenAI API currently only supports a single image input per request.
          generateContentRequest(
            com.google.mlkit.genai.prompt.ImagePart(images.first()),
            TextPart(prompt),
          ) {
            this.temperature = temperature
            this.topK = topK
            this.maxOutputTokens = maxOutputTokens
          }
        } else {
          generateContentRequest(TextPart(prompt)) {
            this.temperature = temperature
            this.topK = topK
            this.maxOutputTokens = maxOutputTokens
          }
        }
      val flow = instance.generativeModel.generateContentStream(request)

      var fullResponse = ""
      var completed = false
      flow.collect { response ->
        if (completed) return@collect
        val candidate = response.candidates.firstOrNull()
        val text = candidate?.text ?: ""

        fullResponse += text
        if (candidate?.finishReason != null) {
          completed = true
          appendHistory(instance, input, fullResponse)
          resultListener(text, true, null)
        } else {
          resultListener(text, false, null)
        }
      }
      if (!completed) {
        // The stream ended without a finishReason (or emitted nothing at all). Without
        // this, done=true was never delivered and the chat stayed in "generating" forever,
        // and the exchange was missing from the history sent with the next prompt.
        appendHistory(instance, input, fullResponse)
        resultListener("", true, null)
      }
    } catch (e: CancellationException) {
      Log.i(TAG, "The inference is cancelled.")
      // Deliver done: callers waiting for completion (benchmark, agent
      // panel, generation queue) hung forever when it was swallowed.
      resultListener("", true, null)
    } catch (e: Exception) {
      Log.e(TAG, "onError", e)
      onError("Error: ${e.message}")
    }
  }

  // Update the token limit of the model based on the value from AICore.
  private suspend fun updateTokenLimit(model: Model, generativeModel: GenerativeModel) {
    val tokenLimit =
      try {
        generativeModel.getTokenLimit()
      } catch (e: Exception) {
        -1
      }
    if (tokenLimit > 0) {
      val configMap = model.configValues.toMutableMap()
      configMap[ConfigKeys.MAX_TOKENS.label] = tokenLimit.toString()
      model.configValues = configMap
    }
  }

  // Get the generative model from AICore based on the model config.
  private fun getGenerativeModel(model: Model) =
    Generation.getClient(generationConfig { modelConfig = model.toAICoreModelConfig() })

  private fun Model.toAICoreModelConfig() = modelConfig {
    releaseStage =
      if (aicoreReleaseStage == AICoreModelReleaseStage.PREVIEW) {
        ModelReleaseStage.PREVIEW
      } else {
        ModelReleaseStage.STABLE
      }
    preference =
      if (aicorePreference == AICoreModelPreference.FULL) {
        ModelPreference.FULL
      } else {
        ModelPreference.FAST
      }
  }

  private fun logAICoreAccessDetails(context: Context) {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
      Log.w(
        TAG,
        "AICore is not accessible: Android version is ${android.os.Build.VERSION.SDK_INT}. It requires at least Android T (API 33).",
      )
      return
    }

    val allowedPackages =
      setOf(
        "com.simorgh",
        "org.persia.simorgh.lab",
      )
    val packageName = context.packageName
    if (!allowedPackages.contains(packageName)) {
      Log.w(
        TAG,
        "AICore is not accessible: Package name '$packageName' is not allowlisted in AICore. " +
          "Allowed package names: $allowedPackages",
      )
    }

    val isInstalled =
      try {
        context.packageManager.getPackageInfo("com.google.android.aicore", 0)
        true
      } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
        false
      }
    if (!isInstalled) {
      Log.w(
        TAG,
        "AICore is not accessible: com.google.android.aicore is not installed on this device.",
      )
    }
  }

  private fun appendHistory(instance: AICoreModelInstance, input: String, response: String) {
    instance.chatHistory.add(AICoreChatMessage(isUser = true, text = input))
    instance.chatHistory.add(AICoreChatMessage(isUser = false, text = response))
    // History is resent in full every turn; unbounded growth guaranteed a
    // token-limit error on long chats, which then wiped the session.
    // Keep the most recent turns.
    while (instance.chatHistory.size > MAX_HISTORY_MESSAGES) {
      instance.chatHistory.removeAt(0)
    }
  }

  private fun formatChatPrompt(chatHistory: List<AICoreChatMessage>, input: String): String =
    buildString {
      for (message in chatHistory) {
        val role = if (message.isUser) "user" else "model"
        append(role).append(": ").append(message.text).append("\n")
      }
      append("user: ").append(input).append("\nmodel: ")
    }
}

