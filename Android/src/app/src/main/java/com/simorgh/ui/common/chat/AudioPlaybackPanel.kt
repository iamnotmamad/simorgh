package com.simorgh.ui.common.chat

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.MAX_AUDIO_CLIP_DURATION_SEC
import com.simorgh.ui.theme.customColors
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AGAudioPlaybackPanel"
private const val BAR_SPACE = 2
private const val BAR_WIDTH = 2
private const val MIN_BAR_COUNT = 16
private const val MAX_BAR_COUNT = 48

internal fun waveformBarCount(durationInSeconds: Double, maxDurationSeconds: Int): Int {
  if (!isValidWaveformDuration(durationInSeconds, maxDurationSeconds)) {
    return MIN_BAR_COUNT
  }
  val f = waveformDurationFraction(durationInSeconds, maxDurationSeconds)
  return waveformBarCountFromFraction(f)
}

internal fun audioClipDurationSeconds(audioByteCount: Int, sampleRate: Int): Double {
  if (!isValidAudioClipInput(audioByteCount, sampleRate)) return 0.0
  // PCM 16-bit
  val bytesPerSample = 2
  val bytesPerFrame = audioBytesPerFrame(bytesPerSample)
  val totalFrames = audioByteCount.toDouble() / bytesPerFrame
  // A non-positive rate (corrupt restored clip) made the duration
  // Infinity; the play button already refuses such clips.
  return totalFrames / sampleRate
}

internal fun waveformWidthDp(barCount: Int): Int {
  if (barCount <= 0) return 0
  return barCount * BAR_WIDTH + (barCount - 1) * BAR_SPACE
}

internal fun audioDurationLabel(durationInSeconds: Double): String {
  return "${"%.1f".format(durationInSeconds)}s"
}

// Ceil, not floor: with floor division the tail of the clip never appeared in the waveform.
internal fun waveformChunkSize(sampleCount: Int, barCount: Int): Int {
  return (sampleCount + barCount - 1) / barCount
}

internal fun normalizedWaveformAmplitude(maxAmplitude: Double): Float {
  return (maxAmplitude / Short.MAX_VALUE).toFloat().coerceIn(0f, 1f)
}

internal fun waveformChunkEnd(chunkStart: Int, chunkSize: Int, sampleCount: Int): Int {
  return (chunkStart + chunkSize).coerceAtMost(sampleCount)
}

internal fun waveformScaleFactor(maxLevel: Float): Float {
  return 0.9f / maxLevel
}

internal fun waveformChunkStart(index: Int, chunkSize: Int): Int {
  return index * chunkSize
}

internal fun scaledWaveformLevel(level: Float, scaleFactor: Float): Float {
  return level * scaleFactor
}

internal fun waveformMaxLevel(levels: List<Float>): Float {
  return levels.max()
}

internal fun waveformSampleCount(rawDataSize: Int): Int {
  return rawDataSize / 2
}

internal fun emptyWaveformLevels(barCount: Int): List<Float> {
  return List(barCount) { 0f }
}

internal fun waveformChunkMaxAmplitude(currentMax: Double, sample: Short): Double {
  return maxOf(currentMax, kotlin.math.abs(sample.toDouble()))
}

internal fun audioPlaybackProgress(currentFrames: Int, totalFrames: Int): Float {
  if (totalFrames <= 0) return 0f
  return (currentFrames.toFloat() / totalFrames).coerceIn(0f, 1f)
}

internal fun shouldUpdatePlaybackProgress(currentMs: Long, lastUpdateMs: Long): Boolean {
  return currentMs - lastUpdateMs > 30
}

internal fun audioTotalFrames(rawDataSize: Int): Int {
  // For PCM 16-bit Mono
  return rawDataSize / 2
}

internal fun isAudioPlaybackFinished(currentFrames: Int, totalFrames: Int): Boolean {
  return currentFrames >= totalFrames
}

internal fun audioBytesPerFrame(bytesPerSample: Int): Int {
  return bytesPerSample * 1 // mono
}

internal fun waveformDurationFraction(durationInSeconds: Double, maxDurationSeconds: Int): Double {
  return durationInSeconds / maxDurationSeconds
}

internal fun waveformBarCountFromFraction(fraction: Double): Int {
  // Clamp to the designed range: a restored clip longer than the
  // recording cap (or with a tiny stored sample rate) produced
  // millions of bars -- an equally huge amplitude list and canvas
  // width -- and OOM/crashed when the history was opened.
  return ((MAX_BAR_COUNT - MIN_BAR_COUNT) * fraction + MIN_BAR_COUNT)
    .toInt()
    .coerceIn(MIN_BAR_COUNT, MAX_BAR_COUNT)
}

internal fun isValidWaveformDuration(durationInSeconds: Double, maxDurationSeconds: Int): Boolean {
  return !durationInSeconds.isNaN() && durationInSeconds > 0.0 && maxDurationSeconds > 0
}

internal fun isValidAudioClipInput(audioByteCount: Int, sampleRate: Int): Boolean {
  return audioByteCount > 0 && sampleRate > 0
}

internal fun waveformBarHeightPx(level: Float, canvasHeightPx: Float): Float {
  if (canvasHeightPx.isNaN() || canvasHeightPx <= 0f) return 0f
  val safeLevel = if (level.isNaN() || level < 0f) 0f else level
  val minimumHeight = if (canvasHeightPx < 1.5f) canvasHeightPx else 1.5f
  return (safeLevel * canvasHeightPx).coerceIn(minimumHeight, canvasHeightPx)
}

internal fun waveformBarWidthPx(canvasWidthPx: Float, barCount: Int, barSpacePx: Float): Float {
  if (barCount <= 0 || canvasWidthPx.isNaN() || canvasWidthPx <= 0f) return 0f
  val safeBarSpacePx = if (barSpacePx.isNaN() || barSpacePx < 0f) 0f else barSpacePx
  return ((canvasWidthPx - safeBarSpacePx * (barCount - 1)) / barCount).coerceAtLeast(0f)
}

internal fun waveformProgressWidthPx(canvasWidthPx: Float, progress: Float): Float {
  if (canvasWidthPx.isNaN() || canvasWidthPx <= 0f) return 0f
  val safeProgress = if (progress.isNaN() || progress < 0f) 0f else progress
  return (canvasWidthPx * safeProgress).coerceIn(0f, canvasWidthPx)
}

internal fun waveformBarLeftPx(index: Int, barWidthPx: Float, barSpacePx: Float): Float {
  if (index <= 0) return 0f
  val safeBarWidthPx = if (barWidthPx.isNaN() || barWidthPx < 0f) 0f else barWidthPx
  val safeBarSpacePx = if (barSpacePx.isNaN() || barSpacePx < 0f) 0f else barSpacePx
  return (index * (safeBarWidthPx + safeBarSpacePx)).coerceAtLeast(0f)
}

/**
 * A Composable that displays an audio playback panel, including play/stop controls, a waveform
 * visualization, and the duration of the audio clip.
 */
@Composable
fun AudioPlaybackPanel(
  audioData: ByteArray,
  sampleRate: Int,
  isRecording: Boolean,
  modifier: Modifier = Modifier,
  onDarkBg: Boolean = false,
) {
  val coroutineScope = rememberCoroutineScope()
  var isPlaying by remember { mutableStateOf(false) }
  val audioTrackState = remember { mutableStateOf<AudioTrack?>(null) }
  // Generation of the current playback session. Stopping and immediately replaying used to
  // let the old coroutine's finally/onCompletion flip isPlaying off for the new session, and
  // its cleanup stopped whatever track was current by then (the new one).
  val playbackGeneration = remember { mutableStateOf(0) }
  val durationInSeconds =
    remember(audioData, sampleRate) {
      audioClipDurationSeconds(audioData.size, sampleRate)
    }
  val barCount =
    remember(durationInSeconds) {
      waveformBarCount(durationInSeconds, MAX_AUDIO_CLIP_DURATION_SEC)
    }
  val amplitudeLevels =
    remember(audioData, barCount) {
      generateAmplitudeLevels(audioData = audioData, barCount = barCount)
    }
  var playbackProgress by remember { mutableFloatStateOf(0f) }

  // Message/attachment rows are composed by position without keys, so this
  // slot can be handed a different clip while the previous one is still
  // playing (history load, model switch, removing an earlier picked clip).
  // The waveform/duration follow the new data, but isPlaying/progress/the
  // AudioTrack belonged to the old clip, which kept playing under the new
  // message. Stop the old session when the clip identity changes.
  val playedClip = remember { mutableStateOf<Pair<ByteArray, Int>?>(null) }
  LaunchedEffect(audioData, sampleRate) {
    val previous = playedClip.value
    if (previous != null && (previous.first !== audioData || previous.second != sampleRate)) {
      playbackGeneration.value++
      val audioTrack = audioTrackState.value
      audioTrack?.stop()
      audioTrack?.release()
      audioTrackState.value = null
      isPlaying = false
      playbackProgress = 0f
    }
    playedClip.value = audioData to sampleRate
  }

  // Reset when a new recording is started.
  LaunchedEffect(isRecording) {
    if (isRecording) {
      playbackGeneration.value++
      val audioTrack = audioTrackState.value
      audioTrack?.stop()
      isPlaying = false
      playbackProgress = 0f
    }
  }

  // Cleanup on Composable Disposal.
  DisposableEffect(Unit) {
    onDispose {
      playbackGeneration.value++
      val audioTrack = audioTrackState.value
      audioTrack?.stop()
      audioTrack?.release()
      audioTrackState.value = null
    }
  }

  Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
    // Button to play/stop the clip.
    IconButton(
      onClick = {
        coroutineScope.launch {
          if (!isPlaying) {
            if (audioData.isEmpty() || sampleRate <= 0) return@launch
            isPlaying = true
            val generation = ++playbackGeneration.value
            playAudio(
              audioTrackState = audioTrackState,
              audioData = audioData,
              sampleRate = sampleRate,
              isCurrent = { playbackGeneration.value == generation },
              onProgress = { if (playbackGeneration.value == generation) playbackProgress = it },
              onCompletion = {
                if (playbackGeneration.value == generation) {
                  playbackProgress = 0f
                  isPlaying = false
                }
              },
            )
          } else {
            playbackGeneration.value++
            stopPlayAudio(audioTrackState = audioTrackState)
            playbackProgress = 0f
            isPlaying = false
          }
        }
      }
    ) {
      Icon(
        if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
        contentDescription =
          stringResource(
            if (isPlaying) R.string.cd_stop_playback_icon else R.string.cd_play_audio_icon
          ),
        tint = if (onDarkBg) Color.White else MaterialTheme.colorScheme.primary,
      )
    }

    // Visualization
    AmplitudeBarGraph(
      amplitudeLevels = amplitudeLevels,
      progress = playbackProgress,
      modifier =
        Modifier.width(waveformWidthDp(barCount).dp).height(24.dp),
      onDarkBg = onDarkBg,
    )

    // Duration
    Text(
      audioDurationLabel(durationInSeconds),
      style = MaterialTheme.typography.labelLarge,
      color = if (onDarkBg) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(start = 12.dp),
    )
  }
}

@Composable
private fun AmplitudeBarGraph(
  amplitudeLevels: List<Float>,
  progress: Float,
  modifier: Modifier = Modifier,
  onDarkBg: Boolean = false,
) {
  val barColor = MaterialTheme.customColors.waveFormBgColor
  val progressColor = if (onDarkBg) Color.White else MaterialTheme.colorScheme.primary

  Canvas(modifier = modifier) {
    val barCount = amplitudeLevels.size
    val barWidth = waveformBarWidthPx(size.width, barCount, BAR_SPACE.dp.toPx())
    val cornerRadius = CornerRadius(x = barWidth, y = barWidth)

    // Use drawIntoCanvas for advanced blend mode operations
    drawIntoCanvas { canvas ->

      // 1. Save the current state of the canvas onto a temporary, offscreen layer
      canvas.saveLayer(size.toRect(), androidx.compose.ui.graphics.Paint())

      // 2. Draw the bars in grey.
      amplitudeLevels.forEachIndexed { index, level ->
        val barHeight = waveformBarHeightPx(level, size.height)
        val left = waveformBarLeftPx(index, barWidth, BAR_SPACE.dp.toPx())
        drawRoundRect(
          color = barColor,
          topLeft = Offset(x = left, y = size.height / 2 - barHeight / 2),
          size = Size(barWidth, barHeight),
          cornerRadius = cornerRadius,
        )
      }

      // 3. Draw the progress rectangle using BlendMode.SrcIn to only draw where the bars already
      // exists.
      val progressWidth = waveformProgressWidthPx(size.width, progress)
      drawRect(
        color = progressColor,
        topLeft = Offset.Zero,
        size = Size(progressWidth, size.height),
        blendMode = BlendMode.SrcIn,
      )

      // 4. Restore the layer, merging it onto the main canvas
      canvas.restore()
    }
  }
}

private suspend fun playAudio(
  audioTrackState: MutableState<AudioTrack?>,
  audioData: ByteArray,
  sampleRate: Int,
  isCurrent: () -> Boolean,
  onProgress: (Float) -> Unit,
  onCompletion: () -> Unit,
) {
  Log.d(TAG, "Start playing audio...")

  try {
    withContext(Dispatchers.IO) {
      var lastProgressUpdateMs = 0L
      audioTrackState.value?.release()
      val audioTrack =
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setTransferMode(AudioTrack.MODE_STATIC)
          .setBufferSizeInBytes(audioData.size)
          .build()

      val totalFrames = audioTotalFrames(audioData.size)

      audioTrackState.value = audioTrack
      audioTrack.write(audioData, 0, audioData.size)
      audioTrack.play()

      // Coroutine to monitor progress. The delay matters: without it this was a busy-spin
      // hammering playbackHeadPosition for the whole clip (CPU/battery), since only the
      // progress callback was throttled, not the loop itself.
      while (isActive && isCurrent() && audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
        val currentFrames = audioTrack.playbackHeadPosition
        if (isAudioPlaybackFinished(currentFrames, totalFrames)) {
          break // Exit loop when playback is done
        }
        val progress = audioPlaybackProgress(currentFrames, totalFrames)
        val curMs = System.currentTimeMillis()
        if (shouldUpdatePlaybackProgress(curMs, lastProgressUpdateMs)) {
          onProgress(progress)
          lastProgressUpdateMs = curMs
        }
        delay(30)
      }

      // Stop only this session's track, never a newer session's.
      if (isActive && isCurrent()) {
        audioTrack.stop()
      }
    }
  } catch (e: Exception) {
    // Ignore
  } finally {
    onProgress(1f)
    onCompletion()
  }
}

private fun stopPlayAudio(audioTrackState: MutableState<AudioTrack?>) {
  Log.d(TAG, "Stopping playing audio...")

  val audioTrack = audioTrackState.value
  audioTrack?.stop()
  audioTrack?.release()
  audioTrackState.value = null
}

/**
 * Processes a raw PCM 16-bit audio byte array to generate a list of normalized amplitude levels for
 * visualization.
 */
internal fun generateAmplitudeLevels(audioData: ByteArray, barCount: Int): List<Float> {
  if (audioData.isEmpty()) {
    return emptyWaveformLevels(barCount)
  }

  // 1. Parse bytes into 16-bit short samples (PCM 16-bit)
  val shortBuffer = ByteBuffer.wrap(audioData).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
  val samples = ShortArray(waveformSampleCount(audioData.size))
  shortBuffer.get(samples)

  if (samples.isEmpty()) {
    return emptyWaveformLevels(barCount)
  }

  // 2. Determine the size of each chunk
  // Ceil, not floor: with floor division the tail of the clip (up to barCount-1 samples,
  // and proportionally more for short clips) never appeared in the waveform.
  val chunkSize = waveformChunkSize(samples.size, barCount)
  val amplitudeLevels = mutableListOf<Float>()

  // 3. Get the max value for each chunk
  for (i in 0 until barCount) {
    val chunkStart = waveformChunkStart(i, chunkSize)
    val chunkEnd = waveformChunkEnd(chunkStart, chunkSize, samples.size)

    var maxAmplitudeInChunk = 0.0

    for (j in chunkStart until chunkEnd) {
      maxAmplitudeInChunk = waveformChunkMaxAmplitude(maxAmplitudeInChunk, samples[j])
    }

    // 4. Normalize the value (0 to 1)
    // Short.MAX_VALUE is 32767.0, a good reference for max amplitude
    val normalizedRms = normalizedWaveformAmplitude(maxAmplitudeInChunk)
    amplitudeLevels.add(normalizedRms)
  }

  // Normalize the resulting levels so that the max value becomes 0.9.
  val maxVal = waveformMaxLevel(amplitudeLevels)
  if (maxVal == 0f) {
    return amplitudeLevels
  }
  val scaleFactor = waveformScaleFactor(maxVal)
  return amplitudeLevels.map { scaledWaveformLevel(it, scaleFactor) }
}


