package com.simorgh.ui.common.modelitem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Recommend
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.MODEL_INFO_ICON_SIZE
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatus
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.RuntimeType
import com.simorgh.data.Task
import com.simorgh.ui.common.ClickableLink
import com.simorgh.ui.common.humanReadableSize
import com.simorgh.ui.common.isBestMemoryFit
import com.simorgh.ui.common.isMemoryLow
import com.simorgh.ui.theme.customColors
import com.simorgh.ui.theme.labelSmallNarrow

/**
 * Composable function to display the model name and its download status information.
 *
 * This function renders the model's name and its current download status, including:
 * - Model name.
 * - Failure message (if download failed).
 * - "Unzipping..." status for unzipping processes.
 * - Model size for successful downloads.
 */
@Composable
fun ModelNameAndStatus(
  model: Model,
  task: Task?,
  downloadStatus: ModelDownloadStatus?,
  isExpanded: Boolean,
  modifier: Modifier = Modifier,
  showModelSizeAndDownloadProgressLabel: Boolean = true,
) {
  var showUpdateDialog by remember { mutableStateOf(false) }

  Column(modifier = modifier) {
    // Show "best overall" only for the first model if it is indeed the best for this task.
    if (task != null && model.bestForTaskIds.contains(task.id) && task.models.firstOrNull() == model) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 6.dp),
      ) {
        Icon(
          Icons.Filled.Star,
          tint = Color(0xFFFCC934),
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Text(
          stringResource(R.string.best_overall),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.alpha(0.6f),
        )
      }
    }

    // Show "Update available" info message label if the model is updatable.
    // Tap to show the detailed update info in a dialog.
    if (model.updatable) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
          Modifier.padding(bottom = 10.dp)
            .then(
              if (model.updateInfo.isNotEmpty()) {
                Modifier.clickable { showUpdateDialog = true }
              } else {
                Modifier
              }
            ),
      ) {
        Icon(
          Icons.Filled.Info,
          tint = MaterialTheme.colorScheme.primary,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Text(
          stringResource(R.string.update_available),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Recommendation logic:
    // If the model is not updatable, show recommendation banner if it fits device RAM.
    if (!model.updatable && task != null && model.bestForTaskIds.contains(task.id)) {
      val context = LocalContext.current
      val memoryStatus = remember(model.name) {
          val memoryLow = isMemoryLow(context = context, model = model)
          val bestFit = isBestMemoryFit(context = context, model = model)
          Pair(memoryLow, bestFit)
      }
      val (memoryLow, bestFit) = memoryStatus

      if (!memoryLow) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(bottom = 10.dp),
        ) {
          Icon(
            Icons.Filled.Recommend,
            tint = MaterialTheme.colorScheme.primary,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Text(
            stringResource(
              if (bestFit) R.string.best_choice_for_your_device
              else R.string.recommended_for_your_device
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (showUpdateDialog) {
      AlertDialog(
        onDismissRequest = { showUpdateDialog = false },
        title = { Text(stringResource(R.string.about_this_update)) },
        text = { Text(model.updateInfo) },
        confirmButton = {
          TextButton(onClick = { showUpdateDialog = false }) {
            Text(stringResource(android.R.string.ok))
          }
        },
      )
    }

    // Model name and action buttons.
    Text(
      model.displayName.ifEmpty { model.name },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.padding(end = 64.dp),
    )

    // Status icon + size + download progress details.
    if (model.runtimeType != RuntimeType.AICORE && showModelSizeAndDownloadProgressLabel) {
      ModelStatusDetails(
        model = model,
        task = task,
        downloadStatus = downloadStatus,
        isExpanded = isExpanded,
        modifier = Modifier.padding(top = 4.dp),
      )
    }

    // Learn more url.
    if (!model.imported && model.learnMoreUrl.isNotEmpty()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.AutoMirrored.Outlined.OpenInNew,
          tint = MaterialTheme.customColors.modelInfoIconColor,
          contentDescription = null,
          modifier = Modifier.size(MODEL_INFO_ICON_SIZE).offset(y = 1.dp),
        )
        ClickableLink(
          model.learnMoreUrl,
          linkText = stringResource(R.string.learn_more),
          textAlign = TextAlign.Left,
        )
      }
    }
  }
}

@Composable
fun ModelStatusDetails(
  model: Model,
  task: Task?,
  downloadStatus: ModelDownloadStatus?,
  isExpanded: Boolean,
  modifier: Modifier = Modifier,
) {
  val inProgress = downloadStatus?.status == ModelDownloadStatusType.IN_PROGRESS
  val isPartiallyDownloaded = downloadStatus?.status == ModelDownloadStatusType.PARTIALLY_DOWNLOADED

  Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
    // Status icon.
    StatusIcon(
      task = task,
      model = model,
      downloadStatus = downloadStatus,
      modifier = Modifier.padding(end = 4.dp),
    )

    // Failure message.
    if (downloadStatus != null && downloadStatus.status == ModelDownloadStatusType.FAILED) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          downloadStatus.errorMessage,
          color = MaterialTheme.colorScheme.error,
          style = labelSmallNarrow,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    // Status label
    else {
      val finalStatusText = remember(model.name, downloadStatus?.receivedBytes, downloadStatus?.totalBytes, downloadStatus?.status, downloadStatus?.bytesPerSecond) {
          var label = model.totalBytes.humanReadableSize()
          if (model.localFileRelativeDirPathOverride.isNotEmpty()) {
            label = "{ext_files_dir}/${model.localFileRelativeDirPathOverride}"
          }

          if (downloadStatus != null) {
            if (inProgress || isPartiallyDownloaded) {
              var totalSizeValue = downloadStatus.totalBytes
              if (totalSizeValue == 0L) {
                totalSizeValue = model.totalBytes
              }
              val receivedStr = downloadStatus.receivedBytes.humanReadableSize(extraDecimalForGbAndAbove = true)
              val totalStr = totalSizeValue.humanReadableSize()

              label = "DOWNLOAD_PROGRESS_PLACEHOLDER|$receivedStr|$totalStr"

              if (downloadStatus.bytesPerSecond > 0) {
                val rateStr = downloadStatus.bytesPerSecond.humanReadableSize()
                // Placeholder like the progress/resuming parts: the display
                // pass used to guess the rate segment by looking for a "/" in
                // it, but humanReadableSize() never emits one, so the rate
                // showed as a bare size with no "/ s" (and any other label
                // containing "/" was misread as a rate).
                label = "$label · DOWNLOAD_RATE_PLACEHOLDER|$rateStr"
              }

              if (isPartiallyDownloaded) {
                label = "$label · RESUMING_PLACEHOLDER"
              }
            } else if (downloadStatus.status == ModelDownloadStatusType.UNZIPPING) {
              label = "UNZIPPING_PLACEHOLDER"
            }
          }
          label
      }

      val context = LocalContext.current
      val displayStatus = remember(finalStatusText) {
          finalStatusText.split(" · ").joinToString(" · ") { line ->
              if (line.startsWith("DOWNLOAD_PROGRESS_PLACEHOLDER|")) {
                  val parts = line.split("|")
                  context.getString(R.string.status_download_progress, parts[1], parts[2])
              } else if (line == "RESUMING_PLACEHOLDER") {
                  context.getString(R.string.status_resuming)
              } else if (line == "UNZIPPING_PLACEHOLDER") {
                  context.getString(R.string.status_unzipping)
              } else if (line.startsWith("DOWNLOAD_RATE_PLACEHOLDER|")) {
                  val parts = line.split("|")
                  val perSecondText = context.getString(R.string.status_per_second)
                  context.getString(R.string.status_download_rate, parts[1], perSecondText)
              } else {
                  line
              }
          }
      }

      Column(
        horizontalAlignment = if (isExpanded) Alignment.CenterHorizontally else Alignment.Start
      ) {
        Text(
          displayStatus,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
          overflow = TextOverflow.Visible,
        )
      }
    }
  }
}


