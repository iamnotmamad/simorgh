package com.simorgh.customtasks.mobileactions

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Model
import com.simorgh.ui.llmchat.LlmChatModelHelper
import com.simorgh.ui.llmchat.LlmModelInstance
import com.simorgh.ui.modelmanager.ModelInitializationStatus
import com.simorgh.ui.modelmanager.ModelInitializationStatusType
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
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

  fun setInputText(text: String) {
    _uiState.update { it.copy(inputText = text) }
  }

  fun setInputLanguage(lang: String) {
    _uiState.update { it.copy(inputLanguage = lang) }
  }

  fun setOutputLanguage(lang: String) {
    _uiState.update { it.copy(outputLanguage = lang) }
  }

  fun translate(model: Model) {
    val state = _uiState.value
    if (state.inputText.isBlank() || model.instance == null) return

    viewModelScope.launch(Dispatchers.Default) {
      _uiState.update { it.copy(processing = true, translatedText = "", error = "") }
      
      val prompt = """
        Translate this paragraph from ${state.inputLanguage} to ${state.outputLanguage}.
        Only output the translated text. Do not add any conversational filler or explanations.
        
        Paragraph:
        ${state.inputText}
      """.trimIndent()

      val instance = model.instance as LlmModelInstance
      instance.conversation.sendMessageAsync(Contents.of(Content.Text(prompt)))
        .catch { e ->
          Log.e(TAG, "Translation failed", e)
          _uiState.update { it.copy(error = e.message ?: "Unknown error", processing = false) }
        }
        .onCompletion {
          _uiState.update { it.copy(processing = false) }
        }
        .collect { partial ->
          _uiState.update { it.copy(translatedText = it.translatedText + partial.toString()) }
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
                status = ModelInitializationStatus(status = ModelInitializationStatusType.INITIALIZED),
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


