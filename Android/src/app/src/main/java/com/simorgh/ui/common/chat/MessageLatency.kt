package com.simorgh.ui.common.chat

// import androidx.compose.ui.tooling.preview.Preview
// import com.simorgh.ui.theme.SimorghTheme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import com.simorgh.ui.common.humanReadableDuration

/** Composable function to display the latency of a chat message, if available. */
@Composable
fun LatencyText(message: ChatMessage) {
  latencyLabel(message.latencyMs)?.let {
    Text(
      it,
      modifier = Modifier.alpha(0.5f).testTag("latency_label"),
      style = MaterialTheme.typography.labelSmall,
    )
  }
}

internal fun latencyLabel(latencyMs: Float): String? {
  return if (latencyMs >= 0) latencyMs.humanReadableDuration() else null
}

// @Preview(showBackground = true)
// @Composable
// fun LatencyTextPreview() {
//   SimorghTheme {
//     Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp))
// {
//       for (latencyMs in listOf(123f, 1234f, 123456f, 7234567f)) {
//         LatencyText(
//           message =
//             ChatMessage(latencyMs = latencyMs, type = ChatMessageType.TEXT, side =
// ChatSide.AGENT)
//         )
//       }
//     }
//   }
// }



