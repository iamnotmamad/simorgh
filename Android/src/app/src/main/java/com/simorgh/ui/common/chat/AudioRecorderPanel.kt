package com.simorgh.ui.common.chat

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.common.calculatePeakAmplitude
import com.simorgh.data.MAX_AUDIO_CLIP_DURATION_SEC
import com.simorgh.data.SAMPLE_RATE
import com.simorgh.data.Task
import com.simorgh.ui.common.getTaskIconColor
import com.simorgh.ui.theme.customColors
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val TAG = "AGAudioRecorderPanel"

private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
private const val PANEL_ALPHA = 0.7f

internal fun recordingElapsedSecondsLabel(elapsedMs: Long): String {
  return "%.1f".format(elapsedMs.toFloat() / 1000f)
}

/**
 * This composable function creates a UI panel for audio recording. It handles the UI state (e.g.,
 * recording vs. idle) and manages the audio recording lifecycle.
 *
 * The panel displays different content based on the recording state:
 * - When idle, it shows a "Tap to record" message and a microphone icon.
 * - When recording, it shows a red indicator, elapsed time, and an "up arrow" icon button to send
 *   the clip.
 *
 * Tapping the record button starts a coroutine to handle audio capture on a background thread.
 * Tapping the "up arrow" button stops the recording, passes the audio data via the onSendAudioClip
 * callback, and resets the state.
 *
 * A DisposableEffect is used to ensure the AudioRecord resource is properly released when the
 * composable is removed from the UI hierarchy.
 */
@Composable
fun AudioRecorderPanel(
  task: Task,
  onAmplitudeChanged: (Int /* 0-32767 */) -> Unit,
  onSendAudioClip: (ByteArray) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var isRecording by remember { mutableStateOf(false) }
  // Identifies the current recording session. Starting is asynchronous (the
  // recorder is created inside a launched coroutine), while stopping, the
  // max-duration callback (IO thread) and closing can all race it: a quick
  // second tap used to stop a not-yet-created recorder, send an empty clip
  // and flip the UI to idle while recording then started anyway; and a
  // manual send racing the max-duration send delivered a second, empty
  // clip. Every finish path claims the session by bumping the generation
  // first, so exactly one of them sends, and a superseded start aborts.
  val sessionGeneration = remember { java.util.concurrent.atomic.AtomicInteger(0) }
  val elapsedMs = remember { mutableLongStateOf(0L) }
  val audioRecordState = remember { mutableStateOf<AudioRecord?>(null) }
  val audioStream = remember { ByteArrayOutputStream() }

  val elapsedSeconds by remember {
    derivedStateOf { recordingElapsedSecondsLabel(elapsedMs.longValue) }
  }

  // Cleanup on Composable Disposal. Stop first so a blocked read() in the recording loop
  // returns and the loop exits instead of spinning on a released recorder.
  DisposableEffect(Unit) {
    onDispose {
      sessionGeneration.incrementAndGet()
      val unused = stopRecording(audioRecordState = audioRecordState, audioStream = audioStream)
    }
  }

  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Close button.
    IconButton(
      onClick = {
        sessionGeneration.incrementAndGet()
        if (isRecording) {
          val unused = stopRecording(audioRecordState = audioRecordState, audioStream = audioStream)
          isRecording = false
        }
        onClose()
      },
      colors =
        IconButtonDefaults.iconButtonColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = PANEL_ALPHA)
        ),
    ) {
      Icon(
        Icons.Rounded.Close,
        contentDescription = stringResource(R.string.close),
        tint = MaterialTheme.colorScheme.onSurface,
      )
    }

    // Controls.
    Row(
      modifier =
        Modifier.clip(CircleShape)
          .weight(1f)
          .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = PANEL_ALPHA))
          .padding(start = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      // Info message when there is no recorded clip and the recording has not started yet.
      if (!isRecording) {
        Text(
          stringResource(R.string.tap_record_to_start),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      // Elapsed seconds when recording in progress.
      else {
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(8.dp)
                .background(MaterialTheme.customColors.recordButtonBgColor, CircleShape)
          )
          Text("$elapsedSeconds s")
        }
      }

      // Record/send button.
      IconButton(
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        onClick = {
          if (!isRecording) {
            // Claim the session synchronously: setting isRecording inside
            // the launched coroutine left a window where a second tap was
            // read as "stop" for a recorder that did not exist yet.
            isRecording = true
            val generation = sessionGeneration.incrementAndGet()
            coroutineScope.launch {
              startRecording(
                context = context,
                audioRecordState = audioRecordState,
                audioStream = audioStream,
                elapsedMs = elapsedMs,
                onAmplitudeChanged = onAmplitudeChanged,
                isSessionCurrent = { generation == sessionGeneration.get() },
                onMaxDurationReached = {
                  if (sessionGeneration.compareAndSet(generation, generation + 1)) {
                    val curRecordedBytes =
                      stopRecording(audioRecordState = audioRecordState, audioStream = audioStream)
                    if (curRecordedBytes.isNotEmpty()) {
                      onSendAudioClip(curRecordedBytes)
                    }
                    isRecording = false
                  }
                },
                onRecordingFailed = {
                  if (sessionGeneration.compareAndSet(generation, generation + 1)) {
                    // Recorder never started (mic busy / permission revoked) or read() failed
                    // mid-clip. Reset the UI instead of crashing or staying "recording"
                    // forever, and send whatever was captured before the failure.
                    val curRecordedBytes =
                      stopRecording(audioRecordState = audioRecordState, audioStream = audioStream)
                    if (curRecordedBytes.isNotEmpty()) {
                      onSendAudioClip(curRecordedBytes)
                    }
                    isRecording = false
                  }
                },
              )
            }
          } else {
            sessionGeneration.incrementAndGet()
            val curRecordedBytes =
              stopRecording(audioRecordState = audioRecordState, audioStream = audioStream)
            if (curRecordedBytes.isNotEmpty()) {
              onSendAudioClip(curRecordedBytes)
            }
            isRecording = false
          }
        },
        colors = IconButtonDefaults.iconButtonColors(containerColor = getTaskIconColor(task = task)),
      ) {
        Icon(
          if (isRecording) Icons.Rounded.ArrowUpward else Icons.Rounded.Mic,
          contentDescription =
            stringResource(
              if (isRecording) R.string.cd_send_audio_clip_icon else R.string.cd_start_recording
            ),
          tint = Color.White,
        )
      }
    }
  }
}

// Permission is checked in parent composable.
@SuppressLint("MissingPermission")
private suspend fun startRecording(
  context: Context,
  audioRecordState: MutableState<AudioRecord?>,
  audioStream: ByteArrayOutputStream,
  elapsedMs: MutableLongState,
  onAmplitudeChanged: (Int) -> Unit,
  isSessionCurrent: () -> Boolean,
  onMaxDurationReached: () -> Unit,
  onRecordingFailed: () -> Unit,
) {
  Log.d(TAG, "Start recording...")
  audioStream.reset()
  val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
  // getMinBufferSize returns ERROR (-2) / ERROR_BAD_VALUE (-1) when the configuration is not
  // supported; passing that to AudioRecord/ByteArray used to throw and crash the app.
  if (minBufferSize <= 0) {
    Log.e(TAG, "Unsupported recording config, minBufferSize=$minBufferSize")
    onRecordingFailed()
    return
  }

  audioRecordState.value?.release()
  audioRecordState.value = null
  val recorder =
    try {
      AudioRecord(
        MediaRecorder.AudioSource.MIC,
        SAMPLE_RATE,
        CHANNEL_CONFIG,
        AUDIO_FORMAT,
        minBufferSize,
      )
    } catch (e: Exception) {
      Log.e(TAG, "Failed to create AudioRecord", e)
      onRecordingFailed()
      return
    }

  // AudioRecord does not throw when the mic is busy or RECORD_AUDIO was revoked after the
  // permission check; it is created in STATE_UNINITIALIZED and startRecording() then throws
  // IllegalStateException on the IO thread, crashing the app.
  if (recorder.state != AudioRecord.STATE_INITIALIZED) {
    Log.e(TAG, "AudioRecord not initialized, state=${recorder.state}")
    recorder.release()
    onRecordingFailed()
    return
  }

  if (!isSessionCurrent()) {
    // Stopped/closed before the recorder existed; do not start recording
    // behind an idle (or already closed) panel.
    recorder.release()
    return
  }
  audioRecordState.value = recorder
  val buffer = ByteArray(minBufferSize)

  // The function will only return when the recording is done (when stopRecording is called).
  coroutineScope {
    launch(Dispatchers.IO) {
      try {
        recorder.startRecording()
      } catch (e: Exception) {
        Log.e(TAG, "Failed to start recording", e)
        onRecordingFailed()
        return@launch
      }

      val startMs = System.currentTimeMillis()
      elapsedMs.longValue = 0L
      while (audioRecordState.value?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
        val bytesRead = recorder.read(buffer, 0, buffer.size)
        if (!isSessionCurrent()) {
          // Finished by another path while read() was blocked; do not write
          // into the (already sent / next session's) stream.
          break
        }
        if (bytesRead > 0) {
          val currentAmplitude = calculatePeakAmplitude(buffer = buffer, bytesRead = bytesRead)
          onAmplitudeChanged(currentAmplitude)
          audioStream.write(buffer, 0, bytesRead)
        } else if (bytesRead < 0) {
          // ERROR / ERROR_INVALID_OPERATION / ERROR_DEAD_OBJECT (e.g. mic taken by another
          // app or recorder released). Previously this busy-spun until the max duration,
          // burning a CPU core and then sending an empty/silent clip.
          if (audioRecordState.value != null) {
            Log.e(TAG, "AudioRecord.read failed: $bytesRead")
            onRecordingFailed()
          }
          break
        }
        elapsedMs.longValue = System.currentTimeMillis() - startMs
        if (elapsedMs.longValue >= MAX_AUDIO_CLIP_DURATION_SEC * 1000) {
          onMaxDurationReached()
          break
        }
      }
    }
  }
}

private fun stopRecording(
  audioRecordState: MutableState<AudioRecord?>,
  audioStream: ByteArrayOutputStream,
): ByteArray {
  Log.d(TAG, "Stopping recording...")

  val recorder = audioRecordState.value
  try {
    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
      recorder.stop()
    }
  } catch (e: Exception) {
    // stop() throws IllegalStateException if the recorder was never started or already
    // released by a concurrent stop/dispose; releasing below is still required.
    Log.w(TAG, "Failed to stop recorder", e)
  }
  recorder?.release()
  audioRecordState.value = null

  // Atomic drain: a manual send racing the max-duration send must not both
  // read the same bytes and deliver the clip twice; the loser gets empty.
  val recordedBytes =
    synchronized(audioStream) {
      val bytes = audioStream.toByteArray()
      audioStream.reset()
      bytes
    }
  Log.d(TAG, "Stopped. Recorded ${recordedBytes.size} bytes.")

  return recordedBytes
}


