package com.simorgh.ui.common.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.Task
import com.simorgh.ui.common.RotationalLoader
import com.simorgh.ui.common.formatToHourMinSecond
import com.simorgh.ui.common.humanReadableSize
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.theme.labelSmallNarrow

/**
 * Composable function to display a loading animation using a 2x2 grid of images with a synchronized
 * scaling and rotation effect.
 */
@Composable
fun ModelDownloadingAnimation(
  model: Model,
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  // Key on the model name: remember{} with no key captured the first model,
  // so switching to another model that is also downloading kept showing the
  // previous model's progress/error under the new model.
  val downloadStatus by remember(model.name) {
    derivedStateOf { modelManagerUiState.modelDownloadStatus[model.name] }
  }
  val inProgress = downloadStatus?.status == ModelDownloadStatusType.IN_PROGRESS
  val isPartiallyDownloaded = downloadStatus?.status == ModelDownloadStatusType.PARTIALLY_DOWNLOADED
  var curDownloadProgress = 0f

  // Failure message.
  val curDownloadStatus = downloadStatus
  if (curDownloadStatus != null && curDownloadStatus.status == ModelDownloadStatusType.FAILED) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        curDownloadStatus.errorMessage,
        color = MaterialTheme.colorScheme.error,
        style = labelSmallNarrow,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
  // No failure
  else {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(top = 32.dp),
    ) {
      // Loader.
      RotationalLoader(size = 160.dp)

      Spacer(modifier = Modifier.height(32.dp))

      // Download stats
      var sizeLabel = model.totalBytes.humanReadableSize()
      if (curDownloadStatus != null) {
        val strOf = stringResource(R.string.status_of)
        val strPerSecond = stringResource(R.string.status_per_second)
        val strLeft = stringResource(R.string.status_left)
        val strResuming = stringResource(R.string.status_resuming)

        // For in-progress model, show {receivedSize} / {totalSize} - {rate} - {remainingTime}
        if (inProgress || isPartiallyDownloaded) {
          var totalSizeValue = curDownloadStatus.totalBytes
          if (totalSizeValue == 0L) {
            totalSizeValue = model.totalBytes
          }
          val receivedStr =
            curDownloadStatus.receivedBytes.humanReadableSize(extraDecimalForGbAndAbove = true)
          val totalStr = totalSizeValue.humanReadableSize()

          sizeLabel = stringResource(R.string.status_download_progress, receivedStr, totalStr)

          if (curDownloadStatus.bytesPerSecond > 0) {
            val rateStr = curDownloadStatus.bytesPerSecond.humanReadableSize()
            val rateLabel = stringResource(R.string.status_download_rate, rateStr, strPerSecond)
            sizeLabel = "$sizeLabel · $rateLabel"
            if (curDownloadStatus.remainingMs >= 0) {
              sizeLabel =
                "$sizeLabel · ${curDownloadStatus.remainingMs.formatToHourMinSecond()} $strLeft"
            }
          }
          if (isPartiallyDownloaded) {
            sizeLabel = "$sizeLabel $strResuming"
          }

          curDownloadProgress =
            modelDownloadProgress(
              receivedBytes = curDownloadStatus.receivedBytes,
              totalBytes = curDownloadStatus.totalBytes,
              fallbackTotalBytes = model.totalBytes,
            )
        }
        // Status for unzipping.
        else if (curDownloadStatus.status == ModelDownloadStatusType.UNZIPPING) {
          sizeLabel = stringResource(R.string.status_unzipping)
        }
        Text(
          sizeLabel,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.labelMedium,
          textAlign = TextAlign.End,
          overflow = TextOverflow.Visible,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(bottom = 4.dp),
        )
      }
    }
  }
}

internal fun modelDownloadProgress(
  receivedBytes: Long,
  totalBytes: Long,
  fallbackTotalBytes: Long,
): Float {
  val effectiveTotalBytes = if (totalBytes > 0L) totalBytes else fallbackTotalBytes
  if (effectiveTotalBytes <= 0L) return 0f
  return (receivedBytes.toFloat() / effectiveTotalBytes.toFloat()).coerceIn(0f, 1f)
}


