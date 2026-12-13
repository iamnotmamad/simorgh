package com.simorgh.ui.common.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.Task
import com.simorgh.ui.common.modelitem.ModelItem
import com.simorgh.ui.modelmanager.ModelManagerViewModel

@Composable
fun ModelDownloadStatusInfoPanel(
  model: Model,
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()

  // Manages the conditional display of UI elements (download model button and downloading
  // animation) based on the corresponding download status.
  //
  // It uses delayed visibility ensuring they are shown only after a short delay if their
  // respective conditions remain true. This prevents UI flickering and provides a smoother
  // user experience.
  val curStatus = modelManagerUiState.modelDownloadStatus[model.name]
  val downloading =
    curStatus?.status == ModelDownloadStatusType.IN_PROGRESS ||
      curStatus?.status == ModelDownloadStatusType.PARTIALLY_DOWNLOADED ||
      curStatus?.status == ModelDownloadStatusType.UNZIPPING

  Column(
    modifier = Modifier.fillMaxSize(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    // Animation.
    Column(verticalArrangement = Arrangement.Bottom, modifier = Modifier.weight(1f)) {
      AnimatedVisibility(
        visible = downloading,
        enter = scaleIn(initialScale = 0.9f) + fadeIn(),
        exit = scaleOut(targetScale = 0.9f) + fadeOut(),
      ) {
        ModelDownloadingAnimation(
          model = model,
          task = task,
          modelManagerViewModel = modelManagerViewModel,
        )
      }
    }

    // Download button and progress.
    ModelItem(
      model = model,
      task = task,
      modelManagerViewModel = modelManagerViewModel,
      onModelClicked = {},
      onBenchmarkClicked = {},
      expanded = true,
      showDeleteButton = false,
      showBenchmarkButton = false,
      downloadStatus = curStatus,
      modifier = Modifier.padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 16.dp),
    )

    // Info text.
    Column(verticalArrangement = Arrangement.Top, modifier = Modifier.weight(1f)) {
      AnimatedVisibility(
        visible = downloading,
        enter = scaleIn(initialScale = 0.9f) + fadeIn(),
        exit = scaleOut(targetScale = 0.9f) + fadeOut(),
      ) {
        Text(
          stringResource(R.string.download_info_switch_apps),
          style = MaterialTheme.typography.bodyLarge,
          textAlign = TextAlign.End,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
        )
      }

      if (!downloading) {
        Text(
          stringResource(R.string.agent_chat_no_model_selected),
          style = MaterialTheme.typography.bodyLarge,
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 16.dp),
        )
      }
    }
  }
}


