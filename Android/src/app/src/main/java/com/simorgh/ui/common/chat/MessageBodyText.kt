package com.simorgh.ui.common.chat

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.ui.common.BufferedFadingMarkdownText
import com.simorgh.ui.common.MarkdownText

fun detectTextDirection(text: String): LayoutDirection {
  val hasRtl = text.any { ch ->
    ch.code in 0x0591..0x07FF || ch.code in 0xFB1D..0xFDFF || ch.code in 0xFE70..0xFEFC
  }
  return if (hasRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
}

@Composable
fun MessageBodyText(
  message: ChatMessageText,
  inProgress: Boolean,
  horizontalPadding: Dp = 12.dp,
  onCopyClicked: (String) -> Unit = {},
) {
  val messageDirection = detectTextDirection(message.content)
  val tAlign = if (messageDirection == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left

  if (message.side == ChatSide.USER) {
    LongPressCopyContainer(copyText = message.content, onCopyClicked = onCopyClicked) {
      CompositionLocalProvider(LocalLayoutDirection provides messageDirection) {
        MarkdownText(
          text = message.content,
          modifier = Modifier.padding(vertical = 12.dp).padding(horizontal = horizontalPadding),
          textColor = MaterialTheme.colorScheme.onPrimaryContainer,
          linkColor = MaterialTheme.colorScheme.onPrimaryContainer,
          textAlign = tAlign,
        )
      }
    }
  } else if (message.side == ChatSide.AGENT) {
    val cdResponse = stringResource(R.string.cd_model_response_text)
    CompositionLocalProvider(LocalLayoutDirection provides messageDirection) {
      BufferedFadingMarkdownText(
        text = message.content,
        inProgress = inProgress,
        textAlign = tAlign,
        textColor = androidx.compose.ui.graphics.Color.White,
        modifier =
          Modifier.padding(vertical = 12.dp).padding(horizontal = horizontalPadding).semantics(
            mergeDescendants = true
          ) {
            contentDescription = cdResponse
            if (!inProgress) {
              liveRegion = LiveRegionMode.Polite
            }
          },
      )
    }
  }
}
