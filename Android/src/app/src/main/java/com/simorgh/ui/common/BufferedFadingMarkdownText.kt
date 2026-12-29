package com.simorgh.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

private const val FADE_INTERVAL_MS = 120

/**
 * A Composable that displays Markdown text with a smooth fading transition when the text content
 * changes.
 *
 * This is achieved by using two layers of [MarkdownText]. When the input `text` changes:
 * 1. The new text is rendered on a hidden overlay layer (`text2`).
 * 2. The overlay layer is smoothly faded in.
 * 3. Once the fade-in is complete, the base layer (`text1`) is updated to the new text.
 * 4. The overlay layer is instantly hidden, ready for the next text update.
 */
@Composable
fun BufferedFadingMarkdownText(text: String, inProgress: Boolean, modifier: Modifier = Modifier, textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Unspecified, textColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
  var text1 by remember { mutableStateOf(text) }
  var text2 by remember { mutableStateOf("") }
  val alpha2 = remember { Animatable(0f) }
  val currentText by rememberUpdatedState(text)
  val currentInProgress by rememberUpdatedState(inProgress)
  var showOverlay by remember { mutableStateOf(true) }

  LaunchedEffect(Unit) {
    snapshotFlow { currentText }
      .conflate()
      .collect { newText ->
        if (newText == text1) return@collect

        // Outside a generation there is nothing to fade from: this slot is
        // reused by position, so a history load (or a final chunk landing
        // after inProgress flipped off and the overlay was hidden) handed
        // it a different message while showOverlay was false. The fade
        // below then animated the base layer's alpha to 0 with the new
        // text on the hidden overlay, so the old message faded out to
        // blank and the new one popped in. Swap directly instead.
        if (!currentInProgress) {
          text1 = newText
          text2 = ""
          alpha2.snapTo(0f)
          return@collect
        }

        // Set the new text onto the hidden overlay layer
        text2 = newText
        alpha2.snapTo(0f)

        // Smoothly fade the new layout in.
        // Text1 remains 100% solid, unchanged, and stationary underneath.
        alpha2.animateTo(
          1f,
          animationSpec = tween(FADE_INTERVAL_MS, easing = LinearOutSlowInEasing),
        )

        // Swap the background text to match the new text instantly.
        text1 = newText

        // Wait a frame for the overlay layer to fully lay out and draw.
        val unused = awaitFrame()

        // Instantly hide the overlay so we don't double-render the text.
        alpha2.snapTo(0f)
      }
  }

  // Track the previous value ourselves: rememberUpdatedState already holds
  // the new value by the time this effect runs, so the old check
  // (previous && !inProgress) could never be true and the overlay layer
  // stayed composed (double-rendering the text) forever.
  var wasInProgress by remember { mutableStateOf(inProgress) }
  LaunchedEffect(inProgress) {
    if (inProgress) {
      wasInProgress = true
      // A new generation reusing this composable needs the overlay back.
      showOverlay = true
    } else if (wasInProgress) {
      wasInProgress = false
      delay(FADE_INTERVAL_MS.toLong() * 2)
      showOverlay = false
    }
  }

  Box(modifier = modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
    // LAYER 1: Base text.
    SelectionContainer() {
      MarkdownText(text = text1, modifier = Modifier.graphicsLayer { alpha = 1f - alpha2.value }, textAlign = textAlign, textColor = textColor)
    }

    // LAYER 2: Overlay text.
    if (showOverlay) {
      MarkdownText(
        text = text2,
        textAlign = textAlign,
        textColor = textColor,
        modifier =
          // Ignore this layer in terms of accessibility semantics (won't be read by screen
          // readers).
          Modifier.clearAndSetSemantics {}
            .graphicsLayer {
              alpha = alpha2.value
              // Use BlendMode.Plus to ensure that when alpha2 is between 0 and 1,
              // the overlay text is added on top of the base text without
              // darkening or other complex blending effects.
              this.blendMode = BlendMode.Plus
            },
      )
    }
  }
}


