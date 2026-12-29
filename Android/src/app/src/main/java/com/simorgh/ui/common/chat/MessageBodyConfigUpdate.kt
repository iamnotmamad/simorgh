package com.simorgh.ui.common.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simorgh.data.convertValueToTargetType
import com.simorgh.data.getConfigValueString
import com.simorgh.ui.theme.bodySmallNarrow
import com.simorgh.ui.theme.titleSmaller

private data class ConfigRowData(
  val label: String,
  val oldValueDisplay: String,
  val newValueDisplay: String,
  val isChanged: Boolean,
)

/**
 * Composable function to display a message indicating configuration value changes.
 *
 * This function renders a centered row containing a box that displays the old and new values of
 * configuration settings that have been updated.
 */
@Composable
fun MessageBodyConfigUpdate(message: ChatMessageConfigValuesChange) {
  val density = LocalDensity.current
  val windowInfo = LocalWindowInfo.current
  val screenWidthDp = remember { with(density) { windowInfo.containerSize.width.toDp() } }

  val configRows =
    remember(message) {
      val oldValues = message.oldValues
      val newValues = message.newValues
      val commonKeys = commonConfigKeys(oldValues.keys, newValues.keys)
      commonKeys.mapNotNull { key ->
        val config =
          message.model.configs.firstOrNull { it.key.label == key } ?: return@mapNotNull null
        val oldValue: Any =
          convertValueToTargetType(
            value = message.oldValues.getValue(key),
            valueType = config.valueType,
          )
        val newValue: Any =
          convertValueToTargetType(
            value = message.newValues.getValue(key),
            valueType = config.valueType,
          )

        val isChanged = oldValue != newValue
        val oldValueDisplay = getConfigValueString(oldValue, config)
        val newValueDisplay = getConfigValueString(newValue, config)

        ConfigRowData(key, oldValueDisplay, newValueDisplay, isChanged)
      }
    }

  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
    Box(
      modifier =
        Modifier.clip(RoundedCornerShape(4.dp))
          .background(MaterialTheme.colorScheme.tertiaryContainer)
    ) {
      Column(modifier = Modifier.padding(8.dp)) {
        // Title.
        Text(
          "Configs updated",
          color = MaterialTheme.colorScheme.onTertiaryContainer,
          style = titleSmaller,
        )

        Row(modifier = Modifier.padding(top = 8.dp)) {
          // Keys
          Column(modifier = Modifier.widthIn(max = screenWidthDp / 2)) {
            for (rowData in configRows) {
              Text(
                "${rowData.label}:",
                style = bodySmallNarrow,
                modifier = Modifier.alpha(0.6f),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
              )
            }
          }

          Spacer(modifier = Modifier.width(4.dp))

          // Values
          Column {
            for (rowData in configRows) {
              if (!rowData.isChanged) {
                Text(rowData.newValueDisplay, style = bodySmallNarrow, maxLines = 1)
              } else {
                val annotatedString = buildAnnotatedString {
                  withStyle(style = bodySmallNarrow.toSpanStyle()) {
                    append(rowData.oldValueDisplay)
                  }
                  withStyle(style = bodySmallNarrow.copy(fontSize = 12.sp).toSpanStyle()) {
                    append(" ▸ ") // Added spaces for visual separation
                  }
                  withStyle(
                    style =
                      bodySmallNarrow
                        .copy(fontWeight = FontWeight.Bold)
                        .toSpanStyle()
                        .copy(color = MaterialTheme.colorScheme.primary)
                  ) {
                    append(rowData.newValueDisplay)
                  }
                }
                Text(annotatedString, maxLines = 1, lineHeight = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}

internal fun commonConfigKeys(oldKeys: Set<String>, newKeys: Set<String>): List<String> {
  return oldKeys.filter { key -> key in newKeys }
}


