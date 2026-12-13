package com.simorgh.ui.common

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.simorgh.R

/**
 * A composable that displays a pulsing (scaling) loader using the custom image.
 */
@Composable
fun RotationalLoader(size: Dp) {
  val infiniteTransition = rememberInfiniteTransition(label = "infinite")
  val scaleProgress by
    infiniteTransition.animateFloat(
      initialValue = 0.8f,
      targetValue = 1.1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1500, easing = EaseInOut),
          repeatMode = RepeatMode.Reverse,
        ),
    )

  Box(
    modifier = Modifier.size(size).clearAndSetSemantics {},
    contentAlignment = Alignment.Center
  ) {
    Image(
      painter = painterResource(id = R.drawable.con_alpha),
      contentDescription = null,
      modifier = Modifier
        .size(size)
        .graphicsLayer { 
          scaleX = scaleProgress
          scaleY = scaleProgress
        },
      contentScale = ContentScale.Fit,
    )
  }
}


