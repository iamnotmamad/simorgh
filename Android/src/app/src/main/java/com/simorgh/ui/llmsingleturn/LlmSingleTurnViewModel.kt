package com.simorgh.ui.llmsingleturn

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.common.processLlmResponse
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.simorgh.runtime.runtimeHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "AGLlmSingleTurnVM"

// Upper bound for waiting on model initialization before giving up.
private const val INIT_WAIT_TIMEOUT_MS = 180_000L

data class LlmSingleTurnUiState(
  /** Indicates whether the runtime is currently processing a message. */
  val inProgress: Boolean = false,

  /**
   * Indicates whether the model is preparing (before outputting any result and after initializing).
   */
  val preparing: Boolean = false,

  // model -> <template label -> response>
  val responsesByModel: Map<String, Map<String, String>>,

  /** Selected prompt template type. */
  val selectedPromptTemplateType: PromptTemplateType = PromptTemplateType.entries[0],
)

@HiltViewModel
class LlmSingleTurnViewModel @Inject constructor() : ViewModel() {
  private val _uiState = MutableStateFlow(createUiState())
  val uiState = _uiState.asStateFlow()

  // Job of the in-flight generation so stopResponse can cancel the
  // wait-for-initialization phase too, not just the inference itself.
  @Volatile private var generationJob: Job? = null

  // Identifies the current generation. stopResponse clears inProgress
  // immediately, so the user can start a new run while the stopped runtime
  // is still winding down; its late partial/done/error callbacks then wrote
  // into the new run's response slot and cleared its inProgress (enabling a
  // third, parallel run). Every callback captures its generation's token
  // and drops itself once a newer generation (or a stop) supersedes it.
  private val generationToken = AtomicLong(0)

  fun generateResponse(task: Task, model: Model, input: String) {
    // Ignore a second run while one is already in flight; two parallel
    // inferences on the same model corrupt each other's streamed response.
    if (generationJob?.isActive == true) {
      Log.w(TAG, "generateResponse ignored: a generation is already in progress")
      return
    }
    // Capture the template now: reading selectedPromptTemplateType inside the
    // streaming callback would write this response into a different template
    // if the selection changes mid-generation.
    val promptTemplateType = uiState.value.selectedPromptTemplateType
    val token = generationToken.incrementAndGet()
    generationJob =
      viewModelScope.launch(Dispatchers.Default) {
      setInProgress(true)
      setPreparing(true)

      // Wait for instance to be initialized, but not forever: if
      // initialization failed, the UI would stay in "preparing" for good.
      var waitedMs = 0L
      while (model.instance == null) {
        if (waitedMs >= INIT_WAIT_TIMEOUT_MS) {
          if (token != generationToken.get()) {
            return@launch
          }
          Log.e(TAG, "Timed out waiting for model ${model.name} to initialize")
          updateResponse(
            model = model,
            promptTemplateType = promptTemplateType,
            response = "خطا: مدل آماده نشد. دوباره تلاش کنید.",
          )
          setPreparing(false)
          setInProgress(false)
          return@launch
        }
        delay(100)
        waitedMs += 100
      }

      val supportImage =
        model.llmSupportImage &&
          task.id == com.simorgh.data.BuiltInTaskId.LLM_ASK_IMAGE
      val supportAudio =
        model.llmSupportAudio &&
          task.id == com.simorgh.data.BuiltInTaskId.LLM_ASK_AUDIO
      // resetConversation rethrows when creating the fresh conversation
      // fails; uncaught inside this launch it crashed the app (the chat
      // ViewModel retries it, Translate catches it). Surface it in the
      // response slot like an inference error instead.
      try {
        model.runtimeHelper.resetConversation(
          model = model,
          supportImage = supportImage,
          supportAudio = supportAudio,
        )
      } catch (e: Exception) {
        if (token != generationToken.get()) {
          return@launch
        }
        Log.e(TAG, "Failed to reset conversation for model ${model.name}", e)
        updateResponse(
          model = model,
          promptTemplateType = promptTemplateType,
          response = "خطا: مدل آماده نشد. دوباره تلاش کنید.",
        )
        setPreparing(false)
        setInProgress(false)
        return@launch
      }
      delay(500)
      if (token != generationToken.get()) {
        // Stopped (and possibly superseded) while resetting/waiting: do
        // not start inference for a generation nobody is waiting for.
        return@launch
      }

      // Run inference.
      var firstRun = true
      var response = ""
      model.runtimeHelper.runInference(
        model = model,
        input = input,
        resultListener = { partialResult: String, done: Boolean, partialThinkingResult: String? ->
          if (token != generationToken.get()) {
            // Late chunk/done from a stopped generation; the current run
            // owns the response slot and the inProgress flag now.
            return@runInference
          }
          if (firstRun) {
            setPreparing(false)
            firstRun = false
          }

          // Incrementally update the streamed partial results.
          response = processLlmResponse(response = "$response$partialResult")

          // Update response.
          updateResponse(
            model = model,
            promptTemplateType = promptTemplateType,
            response = response,
          )

          if (done) {
            setInProgress(false)
          }
        },
        cleanUpListener = {
          if (token == generationToken.get()) {
            setPreparing(false)
            setInProgress(false)
          }
        },
        onError = { error: String ->
          if (token != generationToken.get()) {
            return@runInference
          }
          // Surface the error instead of silently leaving a blank response.
          Log.e(TAG, "Inference error: $error")
          if (response.isEmpty()) {
            updateResponse(
              model = model,
              promptTemplateType = promptTemplateType,
              response = "خطا: $error",
            )
          }
          setPreparing(false)
          setInProgress(false)
        },
        coroutineScope = viewModelScope,
      )
    }
  }

  fun selectPromptTemplate(model: Model, promptTemplateType: PromptTemplateType) {
    Log.d(TAG, "selecting prompt template: ${promptTemplateType.label}")

    // Clear response.
    updateResponse(model = model, promptTemplateType = promptTemplateType, response = "")

    this._uiState.update { it.copy(selectedPromptTemplateType = promptTemplateType) }
  }

  fun setInProgress(inProgress: Boolean) {
    _uiState.update { it.copy(inProgress = inProgress) }
  }

  fun setPreparing(preparing: Boolean) {
    _uiState.update { it.copy(preparing = preparing) }
  }

  fun updateResponse(model: Model, promptTemplateType: PromptTemplateType, response: String) {
    _uiState.update { currentState ->
      val currentResponses = currentState.responsesByModel
      val modelResponses = currentResponses[model.name]?.toMutableMap() ?: mutableMapOf()
      modelResponses[promptTemplateType.label] = response
      val newResponses = currentResponses.toMutableMap()
      newResponses[model.name] = modelResponses
      currentState.copy(responsesByModel = newResponses)
    }
  }

  fun stopResponse(model: Model) {
    Log.d(TAG, "Stopping response for model ${model.name}...")
    // Cancel the generation coroutine as well: otherwise a prompt stopped
    // while still waiting for initialization runs by itself once the model
    // becomes ready.
    // Invalidate the stopped generation's callbacks before anything else:
    // the runtime may still deliver partials/done/error after this returns.
    generationToken.incrementAndGet()
    generationJob?.cancel()
    generationJob = null
    viewModelScope.launch(Dispatchers.Default) {
      setPreparing(false)
      setInProgress(false)
      model.runtimeHelper.stopResponse(model)
    }
  }

  private fun createUiState(): LlmSingleTurnUiState {
    val responsesByModel: MutableMap<String, Map<String, String>> = mutableMapOf()
    return LlmSingleTurnUiState(responsesByModel = responsesByModel)
  }
}


