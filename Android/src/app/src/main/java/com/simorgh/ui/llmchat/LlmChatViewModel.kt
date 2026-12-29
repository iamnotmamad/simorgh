package com.simorgh.ui.llmchat

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.lifecycle.viewModelScope
import com.simorgh.common.SystemPromptHelper
import com.simorgh.data.ConfigKeys
import com.simorgh.data.Model
import com.simorgh.data.SystemPromptRepository
import com.simorgh.data.Task
import com.simorgh.proto.UserData
import com.simorgh.runtime.runtimeHelper
import com.simorgh.ui.common.chat.ChatMessageAudioClip
import com.simorgh.ui.common.chat.ChatMessageError
import com.simorgh.ui.common.chat.ChatMessageInfo
import com.simorgh.ui.common.chat.ChatMessageLoading
import com.simorgh.ui.common.chat.ChatMessageText
import com.simorgh.ui.common.chat.ChatMessageThinking
import com.simorgh.ui.common.chat.ChatMessageType
import com.simorgh.ui.common.chat.ChatMessageWarning
import com.simorgh.ui.common.chat.ChatSide
import com.simorgh.ui.common.chat.ChatViewModel
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ToolProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "AGLlmChatViewModel"

// Upper bound for waiting on model initialization before giving up with an
// error instead of polling forever.
private const val MODEL_INIT_TIMEOUT_MS = 180_000L

@OptIn(ExperimentalApi::class)
open class LlmChatViewModelBase(
  private val systemPromptRepository: SystemPromptRepository? = null,
  userDataDataStore: DataStore<UserData>? = null,
  private val modelFeedbackRepository: Any? = null,
) : ChatViewModel(userDataDataStore) {
  // The in-flight generateResponse coroutine, so stopResponse can cancel it
  // while it is still waiting for the model instance. Without this, a stopped
  // prompt would run by itself once the model finished initializing later.
  private var generateJob: Job? = null

  // The in-flight runAgain wait-for-init coroutine. It used to be
  // fire-and-forget: stop/reset could not cancel it, so a prompt the
  // user had already abandoned was cloned into the new session and
  // generated once the model finished initializing, and a double tap
  // queued the same prompt twice (inProgress stays false while waiting,
  // so the button stays enabled).
  private var runAgainJob: Job? = null

  // Generation serialization + stale-token invalidation. Several UI paths
  // (history sheet, prompt templates, skill/MCP toggles) could start a
  // second generation on the same Conversation while one was streaming:
  // both listeners wrote into "the last message", tokens interleaved into
  // the wrong bubble, and one done switched off the other's inProgress.
  // Requests now queue, and stop/reset bump the generation id so late
  // tokens from a cancelled stream are ignored instead of landing in the
  // next session.
  private data class PendingGeneration(
    val model: Model,
    val input: String,
    val images: List<Bitmap>,
    val audioMessages: List<ChatMessageAudioClip>,
    val onFirstToken: (Model) -> Unit,
    val onStart: () -> Unit,
    val onDone: () -> Unit,
    val onError: (String) -> Unit,
    val allowThinking: Boolean,
  )

  private val generationLock = Any()
  private var generating = false

  // Session resets are launched on Dispatchers.Default, so two resets
  // requested back to back (skill/MCP toggle, then history load or a
  // system-prompt change) could run out of order or concurrently: the
  // older reset then overwrote the newer session's conversation, cleared
  // isResettingSession while the newer reset was still running (letting
  // the user send into a half-reset session), and fired its onDone into
  // the new session. Serialize resets and let only the latest request
  // do the work, clear the flag, and call onDone.
  private val resetLock = Any()
  private var resetGeneration = 0L
  private val resetMutex = Mutex()
  private var generationId = 0L
  private val pendingGenerations = ArrayDeque<PendingGeneration>()

  private val _uiSystemPrompt = MutableStateFlow("")
  val uiSystemPrompt = _uiSystemPrompt.asStateFlow()

  /**
   * Sets the system prompt in the UI.
   *
   * This method updates the UI system prompt without saving it to the repository or resetting the
   * session. It is primarily used for initializing the UI system prompt.
   *
   * @param systemPrompt The new system prompt to set in the UI.
   */
  fun setUISystemPrompt(systemPrompt: String) {
    _uiSystemPrompt.value = systemPrompt
  }

  /**
   * Loads the system prompt for the given [task] from the repository.
   *
   * @param task The task to load the system prompt for.
   */
  fun loadSystemPrompt(task: Task) {
    viewModelScope.launch {
      val effectivePrompt =
        SystemPromptHelper.getEffectiveSystemPrompt(systemPromptRepository, task)
      _uiSystemPrompt.value = effectivePrompt
    }
  }

  /**
   * Applies a system prompt change to the given [task] and [model].
   *
   * This method updates the UI system prompt, saves the new prompt to the repository, and resets
   * the session with the new prompt.
   *
   * @param task The task to apply the system prompt change to.
   * @param model The model to apply the system prompt change to.
   * @param newPrompt The new system prompt to apply.
   * @param systemPromptUpdatedMessage The message to add to the chat after the system prompt is
   *   updated.
   */
  fun applySystemPromptChange(
    task: Task,
    model: Model,
    newPrompt: String,
    systemPromptUpdatedMessage: String,
    // Agent chat must rebuild its skill/MCP-injected instruction and keep its
    // tools: resetting with the bare prompt and no tools silently killed
    // tool calling until the next manual session reset.
    buildSystemInstruction: ((String) -> Contents)? = null,
    tools: List<ToolProvider> = listOf(),
    enableConversationConstrainedDecoding: Boolean = false,
  ) {
    // Blank means "back to the task default" (see SystemPromptRepository);
    // the live session must use that same effective prompt, not an empty
    // system instruction.
    val effectivePrompt = newPrompt.takeIf { it.isNotBlank() } ?: task.defaultSystemPrompt
    _uiSystemPrompt.value = effectivePrompt
    viewModelScope.launch {
      systemPromptRepository?.updateSystemPrompt(task.id, newPrompt)
      resetSession(
        task = task,
        model = model,
        systemInstruction =
          buildSystemInstruction?.invoke(effectivePrompt) ?: Contents.of(effectivePrompt),
        tools = tools,
        // Hardcoded true forced vision/audio encoders onto text-only models
        // (init failure / wasted RAM); use the model's capabilities, as the
        // initial session creation does.
        supportImage = model.llmSupportImage,
        supportAudio = model.llmSupportAudio,
        onDone = { addMessage(model, ChatMessageInfo(content = systemPromptUpdatedMessage)) },
        enableConversationConstrainedDecoding = enableConversationConstrainedDecoding,
      )
    }
  }

  fun generateResponse(
    model: Model,
    input: String,
    images: List<Bitmap> = listOf(),
    audioMessages: List<ChatMessageAudioClip> = listOf(),
    onFirstToken: (Model) -> Unit = {},
    onStart: () -> Unit = {},
    onDone: () -> Unit = {},
    onError: (String) -> Unit,
    allowThinking: Boolean = false,
  ) {
    val request =
      PendingGeneration(
        model,
        input,
        images,
        audioMessages,
        onFirstToken,
        onStart,
        onDone,
        onError,
        allowThinking,
      )
    val startNow =
      synchronized(generationLock) {
        if (generating) {
          pendingGenerations.addLast(request)
          false
        } else {
          generating = true
          true
        }
      }
    if (startNow) {
      startGeneration(request)
    } else {
      Log.d(TAG, "Generation already in progress; queueing request")
    }
  }

  private fun finishGeneration() {
    val next =
      synchronized(generationLock) {
        generating = false
        if (pendingGenerations.isEmpty()) {
          null
        } else {
          generating = true
          pendingGenerations.removeFirst()
        }
      }
    if (next != null) {
      startGeneration(next)
    }
  }

  private fun startGeneration(request: PendingGeneration) {
    // Fires when this request actually starts (not when it was queued
    // behind another generation), so per-turn state can be reset without
    // eating the previous turn's not-yet-drained results.
    request.onStart()
    val model = request.model
    val input = request.input
    val images = request.images
    val audioMessages = request.audioMessages
    val onFirstToken = request.onFirstToken
    val onDone = request.onDone
    val onError = request.onError
    val allowThinking = request.allowThinking
    val myGeneration = synchronized(generationLock) { ++generationId }
    fun isStale() = synchronized(generationLock) { myGeneration != generationId }
    // A generation can signal completion more than once: stopping cancels
    // the job (invokeOnCompletion below) AND the runtime still delivers its
    // done callback (LiteRT onDone / AICore cancellation done), and an error
    // can be followed by a done. finishGeneration() is not idempotent -- a
    // second call started the next queued request while the one just
    // started was still streaming (parallel generations interleaving into
    // the same bubble), or cleared `generating` under a prompt the user had
    // already sent. Release the queue exactly once per generation.
    val finished = AtomicBoolean(false)
    fun finishOnce() {
      if (finished.compareAndSet(false, true)) {
        finishGeneration()
      }
    }
    val accelerator = model.getStringConfigValue(key = ConfigKeys.ACCELERATOR, defaultValue = "")
    val job = viewModelScope.launch(Dispatchers.Default) {
      setInProgress(true)
      setPreparing(true)

      // Loading.
      addMessage(model = model, message = ChatMessageLoading(accelerator = accelerator))

      // Wait for instance to be initialized, but not forever: if
      // initialization failed, instance stays null and the UI would hang in
      // the preparing state with no error.
      var waitedMs = 0L
      while (model.instance == null && waitedMs < MODEL_INIT_TIMEOUT_MS) {
        delay(100)
        waitedMs += 100
      }
      if (model.instance == null) {
        if (getLastMessage(model = model) is ChatMessageLoading) {
          removeLastMessage(model = model)
        }
        setInProgress(false)
        setPreparing(false)
        onError("Model initialization timed out")
        finishOnce()
        return@launch
      }
      delay(500)

      // Run inference.
      val audioClips: MutableList<ByteArray> = mutableListOf()
      for (audioMessage in audioMessages) {
        audioClips.add(audioMessage.genByteArrayForWav())
      }

      var firstRun = true
      val start = System.currentTimeMillis()

      try {
        val resultListener: (String, Boolean, String?) -> Unit =
          { partialResult, done, partialThinkingResult ->
            if (isStale()) {
              // Late token/done from a stopped/reset stream: never write it
              // into the current session, and never let its done remove the
              // new generation's loading bubble or switch off its
              // inProgress. Only release the queue (exactly once).
              if (done) {
                finishOnce()
              }
            } else if (partialResult.startsWith("<ctrl") && !done) {
              // Do nothing. Ignore control tokens. (A done chunk must
              // still finalize, otherwise inProgress/queue stick forever.)
            } else {
              // Remove the last message if it is a "loading" message.
              // This will only be done once.
              val lastMessage = getLastMessage(model = model)
              val wasLoading = lastMessage?.type == ChatMessageType.LOADING
              if (wasLoading) {
                removeLastMessage(model = model)
              }

              val thinkingText = partialThinkingResult
              val isThinking = thinkingText != null && thinkingText.isNotEmpty()
              var currentLastMessage = getLastMessage(model = model)

              // If thinking is enabled, add a thinking message.
              if (isThinking) {
                if (currentLastMessage?.type != ChatMessageType.THINKING) {
                  addMessage(
                    model = model,
                    message =
                      ChatMessageThinking(
                        content = "",
                        inProgress = true,
                        side = ChatSide.AGENT,
                        accelerator = accelerator,
                        hideSenderLabel =
                          currentLastMessage?.type == ChatMessageType.COLLAPSABLE_PROGRESS_PANEL,
                      ),
                  )
                }
                updateLastThinkingMessageContentIncrementally(
                  model = model,
                  partialContent = thinkingText!!,
                )
              } else {
                if (currentLastMessage?.type == ChatMessageType.THINKING) {
                  val thinkingMsg = currentLastMessage as ChatMessageThinking
                  if (thinkingMsg.inProgress) {
                    replaceLastMessage(
                      model = model,
                      message =
                        ChatMessageThinking(
                          content = thinkingMsg.content,
                          inProgress = false,
                          side = thinkingMsg.side,
                          accelerator = thinkingMsg.accelerator,
                          hideSenderLabel = thinkingMsg.hideSenderLabel,
                        ),
                      type = ChatMessageType.THINKING,
                    )
                  }
                }
                currentLastMessage = getLastMessage(model = model)
                if (
                  currentLastMessage?.type != ChatMessageType.TEXT ||
                    currentLastMessage.side != ChatSide.AGENT
                ) {
                  // Add an empty message that will receive streaming results.
                  addMessage(
                    model = model,
                    message =
                      ChatMessageText(
                        content = "",
                        side = ChatSide.AGENT,
                        accelerator = accelerator,
                        hideSenderLabel =
                          currentLastMessage?.type == ChatMessageType.COLLAPSABLE_PROGRESS_PANEL ||
                            currentLastMessage?.type == ChatMessageType.THINKING,
                      ),
                  )
                }

                // Incrementally update the streamed partial results.
                val latencyMs: Long = if (done) System.currentTimeMillis() - start else -1
                if (partialResult.isNotEmpty() || wasLoading || done) {
                  updateLastTextMessageContentIncrementally(
                    model = model,
                    partialContent = partialResult,
                    latencyMs = latencyMs.toFloat(),
                  )
                }
              }

              if (firstRun) {
                firstRun = false
                setPreparing(false)
                onFirstToken(model)
              }

              if (done) {
                val finalLastMessage = getLastMessage(model = model)
                if (finalLastMessage?.type == ChatMessageType.THINKING) {
                  val thinkingMsg = finalLastMessage as ChatMessageThinking
                  if (thinkingMsg.inProgress) {
                    replaceLastMessage(
                      model = model,
                      message =
                        ChatMessageThinking(
                          content = thinkingMsg.content,
                          inProgress = false,
                          side = thinkingMsg.side,
                          accelerator = thinkingMsg.accelerator,
                          hideSenderLabel = thinkingMsg.hideSenderLabel,
                        ),
                      type = ChatMessageType.THINKING,
                    )
                  }
                }
                // Drop an empty agent bubble (stop before first token /
                // empty reply) so it is not saved and fed back as
                // Message.model("") on history load.
                val lastMsg = getLastMessage(model = model)
                if (
                  lastMsg is ChatMessageText &&
                    lastMsg.side == ChatSide.AGENT &&
                    lastMsg.content.isEmpty()
                ) {
                  removeLastMessage(model = model)
                }
                setInProgress(false)
                onDone()
                finishOnce()
              }
            }
          }

        val cleanUpListener: () -> Unit = {
          // A stale cleanup must not switch off the new generation's flags.
          if (!isStale()) {
            setInProgress(false)
            setPreparing(false)
          }
        }

        val errorListener: (String) -> Unit = errorListener@{ message ->
          if (isStale()) {
            // Late error from a stopped/reset stream: do not finalize the
            // new generation's bubbles or flags; only release the queue.
            finishOnce()
            return@errorListener
          }
          Log.e(TAG, "Error occurred while running inference")
          // Finalize a thinking bubble, otherwise its spinner is saved
          // and restored forever.
          val lastMsg = getLastMessage(model = model)
          if (lastMsg is ChatMessageThinking && lastMsg.inProgress) {
            replaceLastMessage(
              model = model,
              message =
                ChatMessageThinking(
                  content = lastMsg.content,
                  inProgress = false,
                  side = lastMsg.side,
                  accelerator = lastMsg.accelerator,
                  hideSenderLabel = lastMsg.hideSenderLabel,
                ),
              type = ChatMessageType.THINKING,
            )
          }
          if (lastMsg is ChatMessageLoading) {
            removeLastMessage(model = model)
          }
          setInProgress(false)
          setPreparing(false)
          onError(message)
          finishOnce()
        }

        val enableThinking =
          allowThinking &&
            model.getBooleanConfigValue(key = ConfigKeys.ENABLE_THINKING, defaultValue = false)
        val extraContext = if (enableThinking) mapOf("enable_thinking" to "true") else null

        model.runtimeHelper.runInference(
          model = model,
          input = input,
          images = images,
          audioClips = audioClips,
          resultListener = resultListener,
          cleanUpListener = cleanUpListener,
          onError = errorListener,
          coroutineScope = viewModelScope,
          extraContext = extraContext,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error occurred while running inference", e)
        if (!isStale()) {
          setInProgress(false)
          setPreparing(false)
          onError(e.message ?: "")
        }
        finishOnce()
      }
    }
    generateJob = job
    job.invokeOnCompletion { cause ->
      if (cause is CancellationException) {
        finishOnce()
      }
    }
  }

  fun stopResponse(model: Model) {
    Log.d(TAG, "Stopping response for model ${model.name}...")
    // Invalidate the in-flight stream: native cancellation is async and
    // late tokens must not land in the next message/session. The done
    // callback (or the job-cancellation handler, if still waiting for
    // init) releases the generation queue.
    synchronized(generationLock) { generationId++ }
    val lastMsg = getLastMessage(model = model)
    if (lastMsg is ChatMessageLoading) {
      removeLastMessage(model = model)
    } else if (lastMsg is ChatMessageThinking && lastMsg.inProgress) {
      replaceLastMessage(
        model = model,
        message =
          ChatMessageThinking(
            content = lastMsg.content,
            inProgress = false,
            side = lastMsg.side,
            accelerator = lastMsg.accelerator,
            hideSenderLabel = lastMsg.hideSenderLabel,
          ),
        type = ChatMessageType.THINKING,
      )
    }
    setInProgress(false)
    setPreparing(false)
    runAgainJob?.cancel()
    runAgainJob = null
    val jobToCancel = generateJob
    generateJob = null
    model.runtimeHelper.stopResponse(model)
    jobToCancel?.cancel()
    Log.d(TAG, "Done stopping response")
  }

  fun resetSession(
    task: Task,
    model: Model,
    systemInstruction: Contents? = null,
    tools: List<ToolProvider> = listOf(),
    supportImage: Boolean = false,
    supportAudio: Boolean = false,
    onDone: () -> Unit = {},
    enableConversationConstrainedDecoding: Boolean = false,
    initialMessages: List<Message> = listOf(),
    clearHistory: Boolean = true,
  ) {
    // Queued generations belong to the old session; running them after a
    // reset/history-load would inject ghost prompts into the new session.
    synchronized(generationLock) { pendingGenerations.clear() }
    runAgainJob?.cancel()
    runAgainJob = null
    val myResetGeneration = synchronized(resetLock) { ++resetGeneration }
    fun isLatestReset() = synchronized(resetLock) { myResetGeneration == resetGeneration }
    // Claim the resetting state synchronously: setting it inside the
    // launched coroutine left a window where the user could send into
    // the session that was about to be reset.
    setIsResettingSession(true)
    viewModelScope.launch(Dispatchers.Default) {
      resetMutex.withLock {
        // A newer reset was requested before this one got to run; it
        // owns the session now, so this stale reset must not clear
        // messages, reset the conversation, or fire onDone.
        if (!isLatestReset()) {
          return@withLock
        }
        if (clearHistory) {
          clearAllMessages(model = model)
        }
        stopResponse(model = model)

        var resetAttempts = 0
        while (true) {
          try {
            model.runtimeHelper.resetConversation(
              model = model,
              supportImage = supportImage,
              supportAudio = supportAudio,
              systemInstruction = systemInstruction,
              tools = tools,
              enableConversationConstrainedDecoding = enableConversationConstrainedDecoding,
              initialMessages = initialMessages,
            )
            break
          } catch (e: Exception) {
            resetAttempts++
            Log.d(TAG, "Failed to reset session. Trying again ($resetAttempts)")
            // Bound the retry: a permanent failure (bad config, OOM) must not
            // spin forever with the session stuck in the resetting state.
            if (resetAttempts >= 50) {
              Log.e(TAG, "Giving up resetting session after $resetAttempts attempts", e)
              break
            }
          }
          delay(200)
        }
        // Only the latest reset releases the UI and fires onDone: if a
        // newer reset was requested while this one ran, it is queued on
        // resetMutex and will do both when it finishes.
        if (isLatestReset()) {
          setIsResettingSession(false)
          onDone()
        }
      }
    }
  }

  fun runAgain(
    model: Model,
    message: ChatMessageText,
    onError: (String) -> Unit,
    allowThinking: Boolean = false,
  ) {
    // A second tap supersedes the previous wait instead of queueing
    // the same prompt again.
    runAgainJob?.cancel()
    runAgainJob = viewModelScope.launch(Dispatchers.Default) {
      // Wait for model to be initialized, with the same bound as
      // generateResponse so a failed initialization cannot hang forever.
      var waitedMs = 0L
      while (model.instance == null && waitedMs < MODEL_INIT_TIMEOUT_MS) {
        delay(100)
        waitedMs += 100
      }
      if (model.instance == null) {
        onError("Model initialization timed out")
        return@launch
      }
      // Stop/reset/double-tap may have cancelled this wait while the
      // model was initializing; do not resurrect the abandoned prompt.
      ensureActive()

      // Clone the clicked message and add it.
      addMessage(model = model, message = message.clone())

      // Run inference.
      generateResponse(
        model = model,
        input = message.content,
        onError = onError,
        allowThinking = allowThinking,
      )
    }
  }

  fun handleError(
    context: Context,
    task: Task,
    model: Model,
    modelManagerViewModel: ModelManagerViewModel,
    errorMessage: String,
  ) {
    // Remove the "loading" message.
    if (getLastMessage(model = model) is ChatMessageLoading) {
      removeLastMessage(model = model)
    }

    // Show error message.
    addMessage(model = model, message = ChatMessageError(content = errorMessage))

    // Clean up and re-initialize.
    viewModelScope.launch(Dispatchers.Default) {
      modelManagerViewModel.cleanupModel(
        context = context,
        task = task,
        model = model,
        onDone = {
          modelManagerViewModel.initializeModel(
            context = context,
            task = task,
            model = model,
            onDone = {
              // Add a warning message for re-initializing the session.
              addMessage(
                model = model,
                message = ChatMessageWarning(content = "مکالمه بازنشانی شد"),
              )
            },
            onError = {
              addMessage(
                model = model,
                message =
                  ChatMessageError(
                    content = "خطا در بازنشانی مکالمه، لطفاً برنامه را مجدداً راه اندازی کنید"
                  ),
              )
            },
          )
        },
      )
    }
  }
}

@HiltViewModel
class LlmChatViewModel
@Inject
constructor(
  systemPromptRepository: SystemPromptRepository,
  userDataDataStore: DataStore<UserData>,
) : LlmChatViewModelBase(systemPromptRepository, userDataDataStore, null)

@HiltViewModel
class LlmAskImageViewModel
@Inject
constructor(
  systemPromptRepository: SystemPromptRepository,
  userDataDataStore: DataStore<UserData>,
) : LlmChatViewModelBase(systemPromptRepository, userDataDataStore, null)

@HiltViewModel
class LlmAskAudioViewModel
@Inject
constructor(
  systemPromptRepository: SystemPromptRepository,
  userDataDataStore: DataStore<UserData>,
  ) : LlmChatViewModelBase(systemPromptRepository, userDataDataStore, null)

