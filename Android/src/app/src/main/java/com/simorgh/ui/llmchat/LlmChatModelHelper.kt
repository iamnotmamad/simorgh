package com.simorgh.ui.llmchat

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.simorgh.common.cleanUpMediapipeTaskErrorMessage
import com.simorgh.data.Accelerator
import com.simorgh.data.ConfigKeys
import com.simorgh.data.DEFAULT_MAX_TOKEN
import com.simorgh.data.DEFAULT_TEMPERATURE
import com.simorgh.data.DEFAULT_TOPK
import com.simorgh.data.DEFAULT_TOPP
import com.simorgh.data.DEFAULT_VISION_ACCELERATOR
import com.simorgh.data.Model
import com.simorgh.data.ModelCapability
import com.simorgh.runtime.CleanUpListener
import com.simorgh.runtime.LlmModelHelper
import com.simorgh.runtime.ResultListener
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ToolProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope

private const val TAG = "AGLlmChatModelHelper"

data class LlmModelInstance(val engine: Engine, var conversation: Conversation)

object LlmChatModelHelper : LlmModelHelper {
  // Indexed by model name.
  private val cleanUpListeners: MutableMap<String, CleanUpListener> = mutableMapOf()

  @OptIn(ExperimentalApi::class) // opt-in experimental flags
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
    // Re-initializing without cleanup used to overwrite model.instance and
    // leak the previous native engine + conversation for the process life.
    if (model.instance != null) {
      cleanUp(model) {}
    }

    // Prepare options. Clamp to sane ranges: imported-model configs and
    // sliders can produce 0/negative/NaN values that make the native engine
    // fail with a cryptic error (or worse) instead of running.
    val maxTokens =
      model
        .getIntConfigValue(key = ConfigKeys.MAX_TOKENS, defaultValue = DEFAULT_MAX_TOKEN)
        .coerceAtLeast(1)
    val topK =
      model.getIntConfigValue(key = ConfigKeys.TOPK, defaultValue = DEFAULT_TOPK).coerceAtLeast(1)
    val topP =
      model
        .getFloatConfigValue(key = ConfigKeys.TOPP, defaultValue = DEFAULT_TOPP)
        .let { if (it.isNaN()) DEFAULT_TOPP else it.coerceIn(0.01f, 1.0f) }
    val temperature =
      model
        .getFloatConfigValue(key = ConfigKeys.TEMPERATURE, defaultValue = DEFAULT_TEMPERATURE)
        .let { if (it.isNaN()) DEFAULT_TEMPERATURE else it.coerceIn(0.0f, 2.0f) }
    val accelerator =
      model.getStringConfigValue(key = ConfigKeys.ACCELERATOR, defaultValue = Accelerator.GPU.label)
    val visionAccelerator =
      model.getStringConfigValue(
        key = ConfigKeys.VISION_ACCELERATOR,
        // The allowlist's per-model vision accelerator was never consumed;
        // every model was forced onto the GPU vision backend.
        defaultValue = model.visionAccelerator.label,
      )
    val visionBackend =
      when (visionAccelerator) {
        Accelerator.CPU.label -> Backend.CPU()
        Accelerator.GPU.label -> Backend.GPU()
        Accelerator.NPU.label ->
          Backend.NPU(nativeLibraryDir = context.applicationInfo.nativeLibraryDir)
        Accelerator.TPU.label ->
          Backend.NPU(nativeLibraryDir = context.applicationInfo.nativeLibraryDir)
        else -> Backend.GPU()
      }
    val shouldEnableImage = supportImage
    val shouldEnableAudio = supportAudio
    val preferredBackend =
      when (accelerator) {
        Accelerator.CPU.label -> Backend.CPU()
        Accelerator.GPU.label -> Backend.GPU()
        Accelerator.NPU.label ->
          Backend.NPU(nativeLibraryDir = context.applicationInfo.nativeLibraryDir)
        Accelerator.TPU.label ->
          Backend.NPU(nativeLibraryDir = context.applicationInfo.nativeLibraryDir)
        else -> Backend.CPU()
      }
    Log.d(TAG, "Preferred backend: $preferredBackend")

    // MALI GPU FIX: Limit max tokens on GPU to prevent memory starvation on Mid-range devices
    val finalMaxTokens = if (preferredBackend is Backend.GPU) {
        if (maxTokens > 1024) 1024 else maxTokens
    } else {
        maxTokens
    }

    val modelPath = model.getPath(context = context)
    val modelFile = File(modelPath)
    if (!modelFile.exists() || (modelFile.isFile && modelFile.length() == 0L)) {
      // Corrupt/partial download or deleted import: fail with a clear
      // message instead of a native crash inside Engine.initialize().
      Log.e(TAG, "Model file missing or empty: $modelPath")
      onDone("Model file is missing or corrupted. Please download it again.")
      return
    }
    val engineConfig =
      EngineConfig(
        modelPath = modelPath,
        backend = preferredBackend,
        visionBackend = if (shouldEnableImage) visionBackend else null,
        audioBackend = if (shouldEnableAudio) Backend.CPU() else null,
        maxNumTokens = finalMaxTokens,
        cacheDir =
          if (modelPath.startsWith("/data/local/tmp"))
            context.getExternalFilesDir(null)?.absolutePath
          else null,
      )

    // Check if the model file supports speculative decoding.
    var supportsSpeculativeDecoding = false
    // Check if the model file supports speculative decoding.
    try {
      com.google.ai.edge.litertlm.Capabilities(modelPath).use {
        supportsSpeculativeDecoding = it.hasSpeculativeDecodingSupport()
      }
    } catch (e: Throwable) {
      // Ignore errors and assume not supported.
      Log.w(TAG, "Failed to check model capabilities: ${e.message}")
    }
    // Create an instance of LiteRT LM engine and conversation.
    // Set as soon as the engine exists and cleared once the instance owns
    // it: initialize() or ConversationConfig construction failing used to
    // leak the native engine (only createConversation was guarded), so
    // every retry with a corrupt model or a GPU/OOM init failure piled up
    // another unclosed engine.
    var engineToCloseOnFailure: Engine? = null
    try {
      var speculativeDecoding = false
      // Check if the model support speculative decoding for the given task type and if the
      // speculative decoding is enabled in the settings.
      if (
        supportsSpeculativeDecoding &&
          model.capabilityToTaskTypes[ModelCapability.SPECULATIVE_DECODING]?.contains(taskId) ==
            true && preferredBackend !is Backend.GPU // STABILITY: Disable speculative on GPU
      ) {
        speculativeDecoding =
          model.getBooleanConfigValue(
            key = ConfigKeys.ENABLE_SPECULATIVE_DECODING,
            defaultValue = false,
          )
      }
      
      // MALI GPU FIX: Enable specific flags for better compatibility
      if (preferredBackend is Backend.GPU) {
          Log.d(TAG, "Applying GPU-specific fixes for Mali/Adreno drivers")
      }

      try {
          ExperimentalFlags.enableSpeculativeDecoding = speculativeDecoding
      } catch (e: Throwable) {
          Log.w(TAG, "ExperimentalFlags.enableSpeculativeDecoding not found")
      }
      Log.d(TAG, "Speculative decoding enabled: $speculativeDecoding")
      
      val engine = Engine(engineConfig)
      engineToCloseOnFailure = engine
      engine.initialize()
      try {
          ExperimentalFlags.enableSpeculativeDecoding = false
      } catch (e: Throwable) {
          // Ignore
      }

      // STABILITY FIX: On GPU, disable constrained decoding if it causes issues
      val finalEnableConstrained = if (preferredBackend is Backend.GPU) false else enableConversationConstrainedDecoding
      
      try {
          ExperimentalFlags.enableConversationConstrainedDecoding = finalEnableConstrained
      } catch (e: NoSuchFieldError) {
          Log.w(TAG, "ExperimentalFlags.enableConversationConstrainedDecoding not found in this LiteRT-LM version")
      }
      
      val conversationConfig = ConversationConfig(
            samplerConfig =
              if (preferredBackend is Backend.GPU) {
                // Use default stable sampler for GPU to avoid Mali driver issues
                null 
              } else if (preferredBackend is Backend.NPU) {
                null
              } else {
                SamplerConfig(
                  topK = topK,
                  topP = topP.toDouble(),
                  temperature = temperature.toDouble(),
                )
              },
            systemInstruction = systemInstruction,
            tools = tools,
          )

      val conversation = engine.createConversation(conversationConfig)
      try {
          ExperimentalFlags.enableConversationConstrainedDecoding = false
      } catch (e: NoSuchFieldError) {
          // Ignore
      }
      model.instance = LlmModelInstance(engine = engine, conversation = conversation)
      engineToCloseOnFailure = null
    } catch (e: Throwable) {
      try {
        engineToCloseOnFailure?.close()
      } catch (_: Throwable) {}
      Log.e(TAG, "Fatal error during model initialization", e)
      onDone(cleanUpMediapipeTaskErrorMessage(e.message ?: "Unknown fatal error"))
      return
    } finally {
      // These are process-global flags. Leaving them set after a failed
      // init silently changed decoding for the next model/task.
      try {
        ExperimentalFlags.enableSpeculativeDecoding = false
      } catch (_: Throwable) {}
      try {
        ExperimentalFlags.enableConversationConstrainedDecoding = false
      } catch (_: Throwable) {}
    }
    onDone("")
  }

  @OptIn(ExperimentalApi::class) // opt-in experimental flags
  override fun resetConversation(
    model: Model,
    supportImage: Boolean,
    supportAudio: Boolean,
    systemInstruction: Contents?,
    tools: List<ToolProvider>,
    enableConversationConstrainedDecoding: Boolean,
    initialMessages: List<Message>,
  ) {
    try {
      Log.d(TAG, "Resetting conversation for model '${model.name}'")

      val instance = model.instance as LlmModelInstance? ?: return
      val oldConversation = instance.conversation

      val engine = instance.engine
      val topK =
        model
          .getIntConfigValue(key = ConfigKeys.TOPK, defaultValue = DEFAULT_TOPK)
          .coerceAtLeast(1)
      val topP =
        model
          .getFloatConfigValue(key = ConfigKeys.TOPP, defaultValue = DEFAULT_TOPP)
          .let { if (it.isNaN()) DEFAULT_TOPP else it.coerceIn(0.01f, 1.0f) }
      val temperature =
        model
          .getFloatConfigValue(key = ConfigKeys.TEMPERATURE, defaultValue = DEFAULT_TEMPERATURE)
          .let { if (it.isNaN()) DEFAULT_TEMPERATURE else it.coerceIn(0.0f, 2.0f) }
      val shouldEnableImage = supportImage
      val shouldEnableAudio = supportAudio
      Log.d(TAG, "Enable image: $shouldEnableImage, enable audio: $shouldEnableAudio")

      val accelerator =
        model.getStringConfigValue(
          key = ConfigKeys.ACCELERATOR,
          defaultValue = Accelerator.GPU.label,
        )
      try {
          ExperimentalFlags.enableConversationConstrainedDecoding =
            enableConversationConstrainedDecoding
      } catch (e: Throwable) {
          Log.w(TAG, "ExperimentalFlags.enableConversationConstrainedDecoding not found")
      }
      // LiteRT-LM allows only one session at a time: close the old
      // conversation before creating the new one, otherwise creation
      // fails with FAILED_PRECONDITION "A session already exists".
      try { oldConversation.cancelProcess() } catch (_: Throwable) {}
      try { oldConversation.close() } catch (_: Throwable) {}
      val newConversation =
        engine.createConversation(
          ConversationConfig(
            samplerConfig =
              // Match initialize(): GPU/NPU/TPU use the default sampler.
              // Reset used to hand GPU a SamplerConfig that initialize
              // deliberately avoided for Mali/Adreno stability, so the
              // first reset changed (and could break) generation.
              if (
                accelerator == Accelerator.GPU.label ||
                  accelerator == Accelerator.NPU.label ||
                  accelerator == Accelerator.TPU.label
              ) {
                null
              } else {
                SamplerConfig(
                  topK = topK,
                  topP = topP.toDouble(),
                  temperature = temperature.toDouble(),
                )
              },
            systemInstruction = systemInstruction,
            tools = tools,
            initialMessages = initialMessages,
          )
        )
      try {
          ExperimentalFlags.enableConversationConstrainedDecoding = false
      } catch (e: Throwable) {
          // Ignore
      }
      instance.conversation = newConversation

      Log.d(TAG, "Resetting done")
    } catch (e: Throwable) {
      Log.d(TAG, "Failed to reset conversation", e)
      // Rethrow so resetSession's retry loop actually sees the failure
      // instead of treating a broken reset as success.
      throw e
    } finally {
      // Process-global flag (see initialize()): if createConversation
      // threw, the reset-to-false after it never ran and constrained
      // decoding stayed on for the next engine/conversation created in
      // this process, silently changing its decoding.
      try {
        ExperimentalFlags.enableConversationConstrainedDecoding = false
      } catch (_: Throwable) {}
    }
  }

  override fun cleanUp(model: Model, onDone: () -> Unit) {
    // Safe cast + always fire onDone: the old early return dropped the
    // callback callers chain re-initialization off, and the unsafe cast
    // crashed if the instance belonged to another runtime.
    val instance = model.instance as? LlmModelInstance
    if (instance == null) {
      cleanUpListeners.remove(model.name)
      // Null only if there is really nothing installed: a non-null
      // instance here belongs to another runtime (fresh re-init), and
      // wiping it would orphan that engine.
      if (model.instance == null) {
        model.instance = null
      }
      onDone()
      return
    }

    // Stop in-flight generation first; closing under a running stream
    // left callbacks writing into the UI after cleanup.
    try {
      instance.conversation.cancelProcess()
    } catch (_: Throwable) {}
    try {
      instance.conversation.close()
    } catch (e: Throwable) {
      Log.e(TAG, "Failed to close the conversation: ${e.message}")
    }

    try {
      instance.engine.close()
    } catch (e: Throwable) {
      Log.e(TAG, "Failed to close the engine: ${e.message}")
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
    // A re-initialize may have installed a fresh instance while this close
    // was blocking; nulling unconditionally would orphan that engine.
    if (model.instance === instance) {
      model.instance = null
    }

    onDone()
    Log.d(TAG, "Clean up done.")
  }

  override fun stopResponse(model: Model) {
    val instance = model.instance as? LlmModelInstance ?: return
    try {
      instance.conversation.cancelProcess()
    } catch (e: Throwable) {
      // Conversation already closed by a racing cleanup/reset.
      Log.w(TAG, "stopResponse on closed conversation: ${e.message}")
    }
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
    val instance = model.instance as? LlmModelInstance
    if (instance == null) {
      onError("LlmModelInstance is not initialized.")
      return
    }

    // Always refresh: keeping the first listener forever meant cleanUp
    // invoked a stale closure from an earlier chat session.
    cleanUpListeners[model.name] = cleanUpListener

    val conversation = instance.conversation

    val contents = mutableListOf<Content>()
    for (image in images) {
      contents.add(Content.ImageBytes(image.toPngByteArray()))
    }
    for (audioClip in audioClips) {
      contents.add(Content.AudioBytes(audioClip))
    }
    // add the text after image and audio for the accurate last token
    if (input.trim().isNotEmpty()) {
      contents.add(Content.Text(input))
    }

    if (contents.isEmpty()) {
      onError("Nothing to send: empty input.")
      return
    }

    try {
      conversation.sendMessageAsync(
      Contents.of(contents),
      object : MessageCallback {
        override fun onMessage(message: Message) {
          val thought = try {
              message.channels["thought"]
          } catch (e: Throwable) {
              null
          }
          resultListener(message.toString(), false, thought)
        }

        override fun onDone() {
          resultListener("", true, null)
        }

        override fun onError(throwable: Throwable) {
          if (throwable is CancellationException) {
            Log.i(TAG, "The inference is cancelled.")
            resultListener("", true, null)
          } else {
            Log.e(TAG, "onError", throwable)
            onError("Error: ${throwable.message}")
          }
        }
      },
        extraContext ?: emptyMap(),
      )
    } catch (e: Throwable) {
      // Closed conversation (racing cleanup/reset) or native send failure:
      // surface it instead of crashing the caller / hanging the UI.
      Log.e(TAG, "sendMessageAsync failed", e)
      onError("Error: ${e.message}")
    }
  }

  private fun Bitmap.toPngByteArray(): ByteArray {
    val stream = ByteArrayOutputStream()
    this.compress(Bitmap.CompressFormat.PNG, 100, stream)
    return stream.toByteArray()
  }
}

