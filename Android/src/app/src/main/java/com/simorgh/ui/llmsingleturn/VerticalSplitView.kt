package com.simorgh.ui.llmsingleturn

// import androidx.compose.ui.tooling.preview.Preview
// import com.simorgh.ui.theme.SimorghTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simorgh.ui.theme.customColors

@Composable
fun VerticalSplitView(
  topView: @Composable () -> Unit,
  bottomView: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  initialRatio: Float = 0.5f,
  minTopHeight: Dp = 250.dp,
  minBottomHeight: Dp = 200.dp,
  handleThickness: Dp = 20.dp,
) {
  // weight() requires a positive value: an initial ratio of 0/1 (or NaN)
  // crashed the first composition.
  var splitRatio by remember { mutableFloatStateOf(if (initialRatio.isNaN()) 0.5f else initialRatio.coerceIn(0.05f, 0.95f)) }
  var columnHeightPx by remember { mutableFloatStateOf(0f) }
  var columnHeightDp by remember { mutableStateOf(0.dp) }
  val localDensity = LocalDensity.current

  Column(
    modifier =
      modifier.fillMaxSize().onGloballyPositioned { coordinates ->
        // Set column height using the LayoutCoordinates
        columnHeightPx = coordinates.size.height.toFloat()
        columnHeightDp = with(localDensity) { coordinates.size.height.toDp() }
      }
  ) {
    Box(modifier = Modifier.fillMaxWidth().weight(splitRatio)) { topView() }

    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(handleThickness)
          .background(MaterialTheme.customColors.agentBubbleBgColor)
          .pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
              change.consume()
              // Dragging before the first layout (columnHeightDp == 0) divided
              // by zero and produced a NaN/Infinity ratio, crashing weight().
              if (columnHeightDp <= 0.dp || columnHeightPx <= 0f) {
                return@detectDragGestures
              }
              val newTopHeightPx = columnHeightPx * splitRatio + dragAmount.y
              val newTopHeightDp = with(localDensity) { newTopHeightPx.toDp() }
              // On short screens (landscape, keyboard open) minTop + minBottom
              // can exceed the column height. Applying both clamps in sequence
              // let the second one override the first and pushed the ratio
              // below 0 or above 1, so weight() threw. Scale the minimums
              // down to fit and clamp the ratio itself as a final guard.
              val effectiveMinTop = minOf(minTopHeight, columnHeightDp / 2)
              val effectiveMinBottom = minOf(minBottomHeight, columnHeightDp / 2)
              val clampedTopDp =
                newTopHeightDp.coerceIn(
                  effectiveMinTop,
                  columnHeightDp - effectiveMinBottom,
                )
              splitRatio = (clampedTopDp / columnHeightDp).coerceIn(0.05f, 0.95f)
            }
          },
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.width(32.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
      )
    }

    Box(modifier = Modifier.fillMaxWidth().weight(1f - splitRatio)) { bottomView() }
  }
}

// @Preview(showBackground = true)
// @Composable
// fun VerticalSplitViewPreview() {
//   SimorghTheme { VerticalSplitView(topView = { Text("top") }, bottomView = { Text("bottom") }) }
// }



