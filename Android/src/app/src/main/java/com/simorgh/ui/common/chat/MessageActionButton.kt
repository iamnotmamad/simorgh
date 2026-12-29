package com.simorgh.ui.common.chat

// import androidx.compose.ui.tooling.preview.Preview
// import com.simorgh.ui.theme.SimorghTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.simorgh.ui.theme.bodySmallNarrow

/** Composable function to display an action button below a chat message. */
@Composable
fun MessageActionButton(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val alpha: Float = messageActionButtonAlpha(enabled)
  Row(
    modifier =
      modifier
        .padding(top = 4.dp)
        .clip(CircleShape)
        .background(
          if (enabled) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
          else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
        )
        .clickable(enabled = enabled) { onClick() }
        .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
  ) {
    Icon(
      icon,
      contentDescription = null,
      modifier = Modifier.size(14.dp).alpha(alpha),
      tint = MaterialTheme.colorScheme.onSecondaryContainer
    )
    Text(
      label,
      color = MaterialTheme.colorScheme.onSecondaryContainer,
      style = bodySmallNarrow,
      modifier = Modifier.alpha(alpha),
    )
  }
}

internal fun messageActionButtonAlpha(enabled: Boolean): Float {
  return if (enabled) 1.0f else 0.3f
}

// @Preview(showBackground = true)
// @Composable
// fun MessageActionButtonPreview() {
//   SimorghTheme {
//     Column {
//       MessageActionButton(label = "run", icon = Icons.Default.PlayArrow, onClick = {})
//       MessageActionButton(
//         label = "run",
//         icon = Icons.Default.PlayArrow,
//         enabled = false,
//         onClick = {})
//     }
//   }
// }



