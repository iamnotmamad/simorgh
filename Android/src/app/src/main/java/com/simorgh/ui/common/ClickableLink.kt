package com.simorgh.ui.common

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.simorgh.firebaseAnalytics
import com.simorgh.ui.theme.customColors

/**
 * Opens [url] without crashing: skill homepages/attribution URLs come from
 * SKILL.md and may lack a scheme ("example.com"), and devices without a
 * browser throw ActivityNotFoundException from openUri. Both used to crash
 * the app on tap.
 */
fun normalizeSafeUrl(url: String): String? {
  val trimmed = url.trim()
  if (trimmed.isEmpty()) return null
  val lower = trimmed.lowercase()
  if (lower.startsWith("mailto:") || lower.startsWith("tel:")) return trimmed
  if (trimmed.contains("://")) {
    // Only web links may leave the app: file://, intent://, simorgh:// and
    // friends from model/skill output must not reach ACTION_VIEW.
    val scheme = lower.substringBefore("://")
    return if (scheme == "http" || scheme == "https") trimmed else null
  }
  // Any other explicit scheme (javascript:, data:, file:, ...) is dropped,
  // but host:port without a scheme still gets https:// prepended.
  val colon = trimmed.indexOf(':')
  if (colon > 0 && trimmed.getOrNull(colon + 1)?.isDigit() != true) {
    val maybeScheme = trimmed.substring(0, colon)
    if (maybeScheme.all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }) {
      return null
    }
  }
  return "https://$trimmed"
}

fun UriHandler.openUriSafely(url: String) {
  val normalized = normalizeSafeUrl(url) ?: return
  runCatching { openUri(normalized) }
}

@Composable
fun buildTrackableUrlAnnotatedString(url: String, linkText: String): AnnotatedString {
  val uriHandler = LocalUriHandler.current
  return buildAnnotatedString {
    withLink(
      link =
        LinkAnnotation.Url(
          url = url,
          styles =
            TextLinkStyles(
              style =
                SpanStyle(
                  color = MaterialTheme.customColors.linkColor,
                  textDecoration = TextDecoration.Underline,
                )
            ),
          linkInteractionListener = {
            uriHandler.openUriSafely(url)
            firebaseAnalytics?.logEvent(
              "resource_link_click",
              Bundle().apply { putString("link_destination", url) },
            )
          },
        )
    ) {
      append(linkText)
    }
  }
}

@Composable
fun ClickableLink(
  url: String,
  linkText: String,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  textAlign: TextAlign = TextAlign.Center,
) {
  val annotatedText = buildTrackableUrlAnnotatedString(url, linkText)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    modifier = modifier,
  ) {
    if (icon != null) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
    }
    Text(
      text = annotatedText,
      textAlign = textAlign,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.padding(start = if (icon != null) 6.dp else 0.dp),
    )
  }
}


