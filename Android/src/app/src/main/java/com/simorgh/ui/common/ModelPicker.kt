package com.simorgh.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.Task
import com.simorgh.ui.common.modelitem.ModelItem
import com.simorgh.ui.modelmanager.ModelManagerViewModel

@Composable
fun ModelPicker(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  onModelSelected: (Model) -> Unit,
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  var showMemoryWarning by remember { mutableStateOf(false) }
  var modelToPick by remember { mutableStateOf<Model?>(null) }
  val context = LocalContext.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

  var selectedTabIndex by remember { mutableIntStateOf(0) }

  Column(modifier = Modifier.padding(bottom = 8.dp).fillMaxHeight(0.85f)) {
    // Title
    Row(
      modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      val taskLabel = if (task.labelRes != 0) stringResource(task.labelRes) else task.label
      Text(
        stringResource(R.string.task_models, taskLabel),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().weight(1f)
      )
    }

    TabRow(
      selectedTabIndex = selectedTabIndex,
      containerColor = Color.Transparent,
      contentColor = MaterialTheme.colorScheme.primary,
      indicator = { tabPositions ->
        if (selectedTabIndex < tabPositions.size) {
            TabRowDefaults.SecondaryIndicator(
                Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex])
            )
        }
      },
      divider = {}
    ) {
      Tab(
        selected = selectedTabIndex == 0,
        onClick = { selectedTabIndex = 0 },
        text = { 
            Text(
                stringResource(R.string.select_downloaded_model), 
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Normal
            ) 
        }
      )
      Tab(
        selected = selectedTabIndex == 1,
        onClick = { selectedTabIndex = 1 },
        text = { 
            Text(
                stringResource(R.string.model_manager), 
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Normal
            ) 
        }
      )
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Model list filters
    val downloadedModels = task.models.filter { 
        modelManagerUiState.modelDownloadStatus[it.name]?.status == ModelDownloadStatusType.SUCCEEDED 
    }
    
    val modelsToShow = if (selectedTabIndex == 0) downloadedModels else task.models

    if (selectedTabIndex == 0 && downloadedModels.isEmpty()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.model_not_downloaded_msg),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp)
            )
        }
    } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = 16.dp, start = 16.dp, end = 16.dp)
        ) {
          items(modelsToShow, key = { "${it.imported}:${it.name}" }) { model ->
            ModelItem(
              model = model,
              task = task,
              modelManagerViewModel = modelManagerViewModel,
              onModelClicked = {
                // Show memory warning before proceeding.
                if (isMemoryLow(context = context, model = model) && 
                    !modelManagerUiState.acknowledgedRamWarningModels.contains(model.name)) {
                  modelToPick = model
                  showMemoryWarning = true
                } else {
                  onModelSelected(model)
                }
              },
              onBenchmarkClicked = {},
              showBenchmarkButton = false,
              downloadStatus = modelManagerUiState.modelDownloadStatus[model.name],
              expanded = false, // Keep it compact in picker by default
              canExpand = true
            )
          }
        }
    }
  }

  if (showMemoryWarning) {
    MemoryWarningAlert(
      onProceeded = {
        val curModelToPick = modelToPick
        if (curModelToPick != null) {
          modelManagerViewModel.acknowledgeRamWarning(curModelToPick.name)
          onModelSelected(curModelToPick)
        }
        showMemoryWarning = false
      },
      onDismissed = { showMemoryWarning = false },
    )
  }
}
