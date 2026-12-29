package com.simorgh.customtasks.mobileactions

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Model
import com.simorgh.runtime.runtimeHelper
import com.simorgh.ui.llmchat.LlmChatModelHelper
import com.simorgh.ui.modelmanager.ModelInitializationStatus
import com.simorgh.ui.modelmanager.ModelInitializationStatusType
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.google.ai.edge.litertlm.Contents
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "TranslateViewModel"

data class TranslateUiState(
  val processing: Boolean = false,
  val inputText: String = "",
  val translatedText: String = "",
  val inputLanguage: String = "Auto",
  val outputLanguage: String = "Persian",
  val error: String = ""
)

@HiltViewModel
class TranslateViewModel
@Inject
constructor(@ApplicationContext private val appContext: Context) : ViewModel() {
  private val _uiState = MutableStateFlow(TranslateUiState())
  val uiState = _uiState.asStateFlow()

  // Bumped whenever the input or a language changes. The input field, paste
  // button and language selectors stay enabled while a translation streams,
  // so without this the old run kept appending under the new input/language
  // and the copy button handed out a translation of text no longer shown.
  // A stale run only releases `processing` when it finishes; it must not
  // write output or errors for the superseded input.
  @Volatile private var runGeneration = 0

  fun setInputText(text: String) {
    if (_uiState.value.inputText == text) return
    runGeneration++
    _uiState.update { it.copy(inputText = text, translatedText = "", error = "") }
  }

  fun setInputLanguage(lang: String) {
    if (_uiState.value.inputLanguage == lang) return
    runGeneration++
    _uiState.update { it.copy(inputLanguage = lang, translatedText = "", error = "") }
  }

  fun setOutputLanguage(lang: String) {
    if (_uiState.value.outputLanguage == lang) return
    runGeneration++
    _uiState.update { it.copy(outputLanguage = lang, translatedText = "", error = "") }
  }

  fun translate(model: Model) {
    val state = _uiState.value
    if (state.inputText.isBlank() || state.processing) return
    if (state.outputLanguage == "Auto") {
      _uiState.update { it.copy(error = "Select an output language") }
      return
    }
    if (model.instance == null) {
      _uiState.update { it.copy(error = "Model is not initialized") }
      return
    }
    // Claim the run synchronously: setting processing inside the launched
    // coroutine left a window where a second tap started a parallel
    // inference on the same conversation and interleaved both outputs.
    _uiState.update { it.copy(processing = true, translatedText = "", error = "") }
    val runId = ++runGeneration

    val prompt = """
      Translate this paragraph from ${state.inputLanguage} to ${state.outputLanguage}.
      Only output the translated text. Do not add any conversational filler or explanations.

      Paragraph:
      ${state.inputText}
    """.trimIndent()

    viewModelScope.launch(Dispatchers.Default) {
      try {
        // Each translation must be stateless. Reusing the conversation made
        // earlier paragraphs leak into later ones and eventually overflowed
        // the context window. resetConversation also works for AICore
        // models, whose instance is not an LlmModelInstance (the old cast
        // crashed for them).
        model.runtimeHelper.resetConversation(
          model = model,
          supportImage = false,
          supportAudio = false,
          systemInstruction =
            Contents.of(
              "You are a professional translator. Translate accurately between languages."
            ),
        )
        model.runtimeHelper.runInference(
          model = model,
          input = prompt,
          resultListener = { partial, done, _ ->
            if (runId != runGeneration) {
              // Input/language changed mid-run: drop this run's output, but
              // still release the button when it finishes.
              if (done) {
                _uiState.update { it.copy(processing = false) }
              }
              return@runInference
            }
            // Append before honoring done: AICore delivers its final chunk
            // together with done=true (LiteRT sends an empty done), so
            // branching on done first dropped the tail of every AICore
            // translation -- and the whole text when it arrived as one chunk.
            _uiState.update {
              it.copy(
                translatedText = it.translatedText + partial,
                processing = it.processing && !done,
              )
            }
          },
          cleanUpListener = {
            // Model cleaned up mid-translation (leaving the screen,
            // model deleted/switched from elsewhere): no done/error
            // follows, so without this `processing` stayed true and
            // the translate button spun forever on return. The chat
            // and prompt-lab ViewModels release their flags here too.
            _uiState.update { it.copy(processing = false) }
          },
          onError = { message ->
            Log.e(TAG, "Translation failed: $message")
            _uiState.update {
              if (runId == runGeneration) {
                it.copy(error = message, processing = false)
              } else {
                it.copy(processing = false)
              }
            }
          },
          coroutineScope = viewModelScope,
        )
      } catch (e: Exception) {
        Log.e(TAG, "Translation failed", e)
        _uiState.update {
          if (runId == runGeneration) {
            it.copy(error = e.message ?: "Unknown error", processing = false)
          } else {
            it.copy(processing = false)
          }
        }
      }
    }
  }

  fun resetEngine(
    context: Context,
    model: Model,
    modelManagerViewModel: ModelManagerViewModel,
    onError: (error: String) -> Unit,
  ) {
    viewModelScope.launch(Dispatchers.Default) {
      modelManagerViewModel.setInitializationStatus(
        model = model,
        status = ModelInitializationStatus(status = ModelInitializationStatusType.NOT_INITIALIZED),
      )
      LlmChatModelHelper.cleanUp(
        model = model,
        onDone = {
          LlmChatModelHelper.initialize(
            context = context,
            model = model,
            taskId = BuiltInTaskId.LLM_TRANSLATE,
            supportImage = false,
            supportAudio = false,
            onDone = { error ->
              modelManagerViewModel.setInitializationStatus(
                model = model,
                status =
                  ModelInitializationStatus(
                    status =
                      if (error.isEmpty()) ModelInitializationStatusType.INITIALIZED
                      else ModelInitializationStatusType.NOT_INITIALIZED
                  ),
              )
              if (error.isNotEmpty()) {
                onError(error)
              }
            },
            systemInstruction = Contents.of("You are a professional translator. Translate accurately between languages."),
          )
        },
      )
    }
  }
}


