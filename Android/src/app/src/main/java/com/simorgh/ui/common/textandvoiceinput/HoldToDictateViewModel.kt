package com.simorgh.ui.common.textandvoiceinput

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "AGHTD"

private const val AUDIO_METER_MIN_DB = -2.0f
private const val AUDIO_METER_MAX_DB = 100.0f

/** The UI state of the HoldToDictateViewModel. */
data class HoldToDictateUiState(val recognizing: Boolean = false, val recognizedText: String = "")

@HiltViewModel
class HoldToDictateViewModel @Inject constructor(@ApplicationContext private val context: Context) :
  ViewModel(), RecognitionListener {
  protected val _uiState = MutableStateFlow(HoldToDictateUiState())
  val uiState = _uiState.asStateFlow()

  private val speechRecognizer: SpeechRecognizer

  // Dictation languages to try for the current session, best first (app language, then en-US),
  // and which one is currently listening. Languages the recognizer reported as not supported
  // are remembered for the lifetime of this ViewModel so later presses skip them directly
  // instead of failing once per press.
  private var languageCandidates: List<String> = listOf(FALLBACK_DICTATION_LANGUAGE)
  private var languageIndex = 0
  private val unsupportedLanguages = mutableSetOf<String>()
  private var stopRequested = false
  private var onRecognitionDone: ((String) -> Unit)? = null
  private var onAmplitudeChanged: ((Int) -> Unit)? = null

  // Incremented whenever a session starts, is cancelled, or ends. Callbacks and the delayed
  // stop below capture the generation they belong to, so a late result/stop from a cancelled or
  // superseded session can never deliver text or kill the session that replaced it.
  private var sessionGeneration = 0
  private var pendingStopJob: Job? = null

  init {
    // Initialize SpeechRecognizer
    speechRecognizer =
      SpeechRecognizer.createSpeechRecognizer(context).apply {
        setRecognitionListener(this@HoldToDictateViewModel)
      }

  }

  private fun recognizerIntent(language: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
      putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    }

  fun startSpeechRecognition(onDone: (String) -> Unit, onAmplitudeChanged: (Int) -> Unit) {
    // A new press supersedes any previous session and its delayed stop; otherwise the old
    // stopListening() fires 500ms later and ends this session, and startListening() on a
    // still-busy recognizer fails with ERROR_RECOGNIZER_BUSY.
    pendingStopJob?.cancel()
    pendingStopJob = null
    if (onRecognitionDone != null) {
      speechRecognizer.cancel()
    }
    sessionGeneration++
    onRecognitionDone = onDone
    this.onAmplitudeChanged = onAmplitudeChanged
    stopRequested = false

    // Dictate in the app's language (e.g. fa-IR for the Persian UI), not always en-US.
    // Languages already known to be unsupported on this device are skipped; if every
    // candidate is known-unsupported, still try the fallback rather than never listening.
    val appLocales = context.resources.configuration.locales
    val appLanguageTag =
      (if (appLocales.isEmpty) Locale.getDefault() else appLocales[0]).toLanguageTag()
    languageCandidates =
      dictationLanguageCandidates(appLanguageTag).filter { it !in unsupportedLanguages }
        .ifEmpty { listOf(FALLBACK_DICTATION_LANGUAGE) }
    languageIndex = 0

    setRecognizedText(text = "")
    setRecognizing(recognizing = true)
    speechRecognizer.startListening(recognizerIntent(languageCandidates[languageIndex]))
  }

  fun stopSpeechRecognition() {
    stopRequested = true
    val generation = sessionGeneration
    pendingStopJob?.cancel()
    pendingStopJob = viewModelScope.launch {
      delay(500)
      if (generation == sessionGeneration) {
        speechRecognizer.stopListening()
        setRecognizing(recognizing = false)
      }
    }
  }

  fun cancelSpeechRecognition() {
    // Actually stop the recognizer and drop the callback: previously only the UI flag was
    // cleared, so the microphone kept listening after slide-to-cancel and onResults still
    // delivered the cancelled speech to onDone, which sends it as a prompt.
    sessionGeneration++
    pendingStopJob?.cancel()
    pendingStopJob = null
    onRecognitionDone = null
    onAmplitudeChanged = null
    speechRecognizer.cancel()
    setRecognizing(recognizing = false)
  }

  override fun onCleared() {
    // SpeechRecognizer holds a bound recognition service; it must be destroyed explicitly.
    sessionGeneration++
    pendingStopJob?.cancel()
    onRecognitionDone = null
    onAmplitudeChanged = null
    speechRecognizer.cancel()
    speechRecognizer.destroy()
    super.onCleared()
  }

  fun setRecognizing(recognizing: Boolean) {
    _uiState.update { it.copy(recognizing = recognizing) }
  }

  fun setRecognizedText(text: String) {
    _uiState.update { it.copy(recognizedText = text) }
  }

  override fun onReadyForSpeech(params: Bundle?) {}

  override fun onBeginningOfSpeech() {}

  override fun onRmsChanged(rmsdB: Float) {
    onAmplitudeChanged?.invoke(convertRmsDbToAmplitude(rmsdB = rmsdB))
  }

  override fun onBufferReceived(buffer: ByteArray?) {}

  override fun onEndOfSpeech() {}

  override fun onError(error: Int) {
    if (onRecognitionDone == null) return
    // The recognizer does not support the requested language (e.g. no Persian recognizer on
    // this device): fall back to the next candidate within the same press instead of losing
    // dictation entirely. If the user already released the button, do not start listening
    // again; the unsupported language is remembered, so the next press goes straight to the
    // fallback. ERROR_LANGUAGE_UNAVAILABLE (pack not downloaded yet) is not remembered, so
    // the app language is retried on a later press once it may be ready.
    if (isLanguageUnsupportedError(error)) {
      if (shouldRememberUnsupportedLanguage(error)) {
        unsupportedLanguages.add(languageCandidates[languageIndex])
      }
      val nextIndex =
        nextDictationLanguageIndex(error, languageIndex, languageCandidates.size, stopRequested)
      if (nextIndex != null) {
        languageIndex = nextIndex
        setRecognizedText(text = "")
        speechRecognizer.startListening(recognizerIntent(languageCandidates[languageIndex]))
        return
      }
    }
    // Without this, any recognition error (no match, busy, network, insufficient permissions)
    // left recognizing=true forever and kept a stale callback for the next session. Do not
    // invoke onDone here: the caller sends whatever it receives as a prompt.
    if (onRecognitionDone == null) return
    sessionGeneration++
    pendingStopJob?.cancel()
    pendingStopJob = null
    onRecognitionDone = null
    onAmplitudeChanged = null
    setRecognizing(recognizing = false)
  }

  override fun onResults(results: Bundle?) {
    // Ignore results from a cancelled/superseded session (callback already dropped), and
    // clear the callback before invoking it so a duplicate onResults cannot send twice.
    val curOnRecognitionDone = onRecognitionDone ?: return
    onRecognitionDone = null
    onAmplitudeChanged = null
    sessionGeneration++
    pendingStopJob?.cancel()
    pendingStopJob = null

    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
    val text = if (matches != null && matches.size > 0) matches.get(0) ?: "" else ""
    setRecognizedText(text)
    setRecognizing(recognizing = false)
    curOnRecognitionDone(text)
  }

  override fun onPartialResults(partialResults: Bundle?) {
    if (onRecognitionDone == null) return
    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
    if (matches != null && matches.size > 0) {
      setRecognizedText(matches.get(0) ?: "")
    } else {
      setRecognizedText("")
    }
  }

  override fun onEvent(eventType: Int, params: Bundle?) {}
}

private const val FALLBACK_DICTATION_LANGUAGE = "en-US"

// SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED / ERROR_LANGUAGE_UNAVAILABLE (API 31);
// literals because minSdk is 28.
private const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
private const val ERROR_LANGUAGE_UNAVAILABLE = 13

/**
 * Languages to try for dictation, best first: the app language, then en-US. A bare language
 * gets a default region (fa -> fa-IR, en -> en-US) because recognizers key on full tags;
 * a tag that already carries a region is kept as-is.
 */
internal fun dictationLanguageCandidates(appLanguageTag: String): List<String> {
  val tag = appLanguageTag.trim()
  val primary =
    when {
      tag.isEmpty() -> FALLBACK_DICTATION_LANGUAGE
      tag.contains('-') -> tag
      tag.equals("fa", ignoreCase = true) -> "fa-IR"
      tag.equals("en", ignoreCase = true) -> FALLBACK_DICTATION_LANGUAGE
      else -> tag
    }
  return listOf(primary, FALLBACK_DICTATION_LANGUAGE).distinct()
}

internal fun isLanguageUnsupportedError(error: Int): Boolean =
  error == ERROR_LANGUAGE_NOT_SUPPORTED || error == ERROR_LANGUAGE_UNAVAILABLE

/** Only "not supported" is permanent; "unavailable" may succeed later (language pack). */
internal fun shouldRememberUnsupportedLanguage(error: Int): Boolean =
  error == ERROR_LANGUAGE_NOT_SUPPORTED

/**
 * Index of the next language to try after [error], or null to end the session: no fallback
 * for other errors, when no candidate remains, or once the user released the button.
 */
internal fun nextDictationLanguageIndex(
  error: Int,
  currentIndex: Int,
  candidateCount: Int,
  stopRequested: Boolean,
): Int? =
  if (
    isLanguageUnsupportedError(error) && !stopRequested && currentIndex + 1 < candidateCount
  ) {
    currentIndex + 1
  } else {
    null
  }

internal fun convertRmsDbToAmplitude(rmsdB: Float): Int {
  // Clamp the input value to the defined range
  var clampedRmsdB = Math.max(rmsdB, AUDIO_METER_MIN_DB)
  clampedRmsdB = Math.min(clampedRmsdB, AUDIO_METER_MAX_DB)

  // Linear scaling to a 0-65535 range
  return ((clampedRmsdB - AUDIO_METER_MIN_DB) * 65535f / (AUDIO_METER_MAX_DB - AUDIO_METER_MIN_DB))
    .toInt()
}


