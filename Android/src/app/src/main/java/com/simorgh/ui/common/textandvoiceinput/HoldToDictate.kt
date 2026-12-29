package com.simorgh.ui.common.textandvoiceinput

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.simorgh.R
import com.simorgh.data.Task
import com.simorgh.ui.common.getTaskBgGradientColors
import kotlin.coroutines.cancellation.CancellationException

private const val TAG = "AGHoldToDictate"

/**
 * A Composable that provides a "Hold to Dictate" functionality.
 *
 * The button is always displayed. Pressing it without RECORD_AUDIO permission requests that
 * permission (it is not requested on entry, and denying it does not hide the button forever:
 * the next press asks again). With permission, press and hold to start speech recognition.
 * Releasing the button stops the recognition. Moving the finger off the button while holding
 * will cancel the recognition.
 */
@Composable
fun HoldToDictate(
  task: Task,
  viewModel: HoldToDictateViewModel,
  onDone: (String) -> Unit,
  onAmplitudeChanged: (Int) -> Unit,
  enabled: Boolean,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsState()
  val context = LocalContext.current

  // After the user grants permission they press again to dictate; nothing to do here.
  val recordAudioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

  Box(
    modifier =
      modifier
        .then(
          if (enabled) {
            Modifier.pointerInput(Unit) {
              detectTapGestures(
                onPress = {
                  if (
                    ContextCompat.checkSelfPermission(
                      context,
                      Manifest.permission.RECORD_AUDIO,
                    ) != PackageManager.PERMISSION_GRANTED
                  ) {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    return@detectTapGestures
                  }
                  viewModel.startSpeechRecognition(
                    onDone = onDone,
                    onAmplitudeChanged = onAmplitudeChanged,
                  )
                  try {
                    awaitRelease()
                  } catch (e: CancellationException) {
                    // Move out of the button to cancel it.
                    viewModel.cancelSpeechRecognition()
                    return@detectTapGestures
                  }

                  // Release to stop recognition.
                  viewModel.stopSpeechRecognition()
                }
              )
            }
          } else {
            Modifier
          }
        )
        .clip(CircleShape)
        .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
        .background(getTaskBgGradientColors(task = task)[1])
        .height(48.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      stringResource(if (uiState.recognizing) R.string.listening else R.string.hold_down_to_talk),
      color = Color.White,
    )
  }
}


