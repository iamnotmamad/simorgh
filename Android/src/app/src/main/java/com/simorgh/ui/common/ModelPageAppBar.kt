package com.simorgh.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.ConfigKeys
import com.simorgh.data.Model
import com.simorgh.data.ModelCapability
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.RuntimeType
import com.simorgh.data.Task
import com.simorgh.data.convertValueToTargetType
import com.simorgh.ui.modelmanager.ModelInitializationStatusType
import com.simorgh.ui.modelmanager.ModelManagerViewModel


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPageAppBar(
  task: Task,
  model: Model,
  modelManagerViewModel: ModelManagerViewModel,
  onBackClicked: () -> Unit,
  onModelSelected: (prev: Model, cur: Model) -> Unit,
  inProgress: Boolean,
  modelPreparing: Boolean,
  modifier: Modifier = Modifier,
  hideModelSelector: Boolean = false,
  useThemeColor: Boolean = false,
  onConfigChanged: (oldConfigValues: Map<String, Any>, newConfigValues: Map<String, Any>) -> Unit =
    { _, _ ->
    },
  allowEditingSystemPrompt: Boolean = false,
  curSystemPrompt: String = "",
  onSystemPromptChanged: (String) -> Unit = {},
  shouldShowHistoryButton: Boolean = false,
  onHistoryClicked: (Model) -> Unit = {},
) {
  var showConfigDialog by remember { mutableStateOf(false) }
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val context = LocalContext.current
  val curDownloadStatus = modelManagerUiState.modelDownloadStatus[model.name]
  val modelInitializationStatus = modelManagerUiState.modelInitializationStatus[model.name]
  val isModelInitializing =
    modelInitializationStatus?.status == ModelInitializationStatusType.INITIALIZING
  val isModelInitialized =
    modelInitializationStatus?.status == ModelInitializationStatusType.INITIALIZED

  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

  CenterAlignedTopAppBar(
    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
        containerColor = MaterialTheme.colorScheme.background
    ),
    title = {
      if (!hideModelSelector) {
        ModelPickerChip(
          enabled = !inProgress,
          task = task,
          initialModel = model,
          modelManagerViewModel = modelManagerViewModel,
          onModelSelected = onModelSelected,
        )
      }
    },
    modifier = modifier,
    // The hamburger menu.
    navigationIcon = {
      val showHamburger = task.id != BuiltInTaskId.LLM_PROMPT_LAB && task.id != BuiltInTaskId.LLM_TRANSLATE
      if (showHamburger) {
          IconButton(onClick = { onHistoryClicked(model) }) {
            Icon(
              imageVector = Icons.Rounded.Menu,
              contentDescription = stringResource(R.string.cd_menu),
              modifier = Modifier.size(32.dp),
              tint = MaterialTheme.colorScheme.onSurface
            )
          }
      }
    },
    // The back button and other actions.
    actions = {
      val downloadSucceeded = curDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED
      val showConfigButton = model.configs.isNotEmpty() && downloadSucceeded
      
      if (showConfigButton) {
        val enableConfigButton = !isModelInitializing && !inProgress && isModelInitialized
        IconButton(
          onClick = { showConfigDialog = true },
          enabled = enableConfigButton,
          modifier = Modifier.alpha(if (!enableConfigButton) 0.5f else 1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = stringResource(R.string.cd_model_settings_icon),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      
      val enableBackButton = !isModelInitializing && !inProgress
      IconButton(onClick = onBackClicked, enabled = enableBackButton) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = stringResource(R.string.cd_navigate_back_icon),
          modifier = Modifier
            .size(32.dp)
            .graphicsLayer { rotationZ = if (isRtl) 180f else 0f },
          tint = MaterialTheme.colorScheme.onSurface
        )
      }
    },
  )

  // Config dialog.
  if (showConfigDialog) {
    // Remove the reset conversation turn count config.
    //
    // This may happen when user imports a model with "enable tiny garden" turned on and use the
    // model in another non-tiny-garden task.
    val modelConfigs = model.configs.toMutableList()
    modelConfigs.removeIf { it.key == ConfigKeys.RESET_CONVERSATION_TURN_COUNT }
    if (!task.allowCapability(ModelCapability.LLM_THINKING, model)) {
      modelConfigs.removeIf { it.key == ConfigKeys.ENABLE_THINKING }
    }
    // Check if the model file supports speculative decoding. This opens the
    // (potentially multi-GB) model file, so it must not run on every
    // recomposition while the dialog is open -- any uiState emission (download
    // progress, init status) re-ran it on the main thread and janked the
    // dialog. remember() runs it once per dialog opening, and only when the
    // speculative-decoding config is actually present on a LiteRT model
    // (for AICore getPath() is not a real file and the check always threw).
    val supportsSpeculativeDecoding =
      remember(model.name, model.version, model.downloadFileName) {
        if (
          model.runtimeType == RuntimeType.AICORE ||
            model.configs.none { it.key == ConfigKeys.ENABLE_SPECULATIVE_DECODING }
        ) {
          false
        } else {
          try {
            com.google.ai.edge.litertlm.Capabilities(model.getPath(context)).use {
              it.hasSpeculativeDecodingSupport()
            }
          } catch (e: Throwable) {
            // Ignore exceptions and assume not supported.
            false
          }
        }
      }
    if (
      !supportsSpeculativeDecoding ||
        !task.allowCapability(ModelCapability.SPECULATIVE_DECODING, model)
    ) {
      modelConfigs.removeIf { it.key == ConfigKeys.ENABLE_SPECULATIVE_DECODING }
    }
    ConfigDialog(
      title = stringResource(R.string.config_dialog_tab_model_configs),
      configs = modelConfigs,
      initialValues = model.configValues,
      onDismissed = { showConfigDialog = false },
      onOk = { curConfigValues, oldSystemPrompt, newSystemPrompt ->
        // Hide config dialog.
        showConfigDialog = false

        // Check if the configs are changed or not. Also check if the model needs to be
        // re-initialized.
        var same = true
        var needReinitialization = false
        for (config in modelConfigs) {
          val key = config.key.label
          val oldValue =
            convertValueToTargetType(
              value = model.configValues.getValue(key),
              valueType = config.valueType,
            )
          val newValue =
            convertValueToTargetType(
              value = curConfigValues.getValue(key),
              valueType = config.valueType,
            )
          if (oldValue != newValue) {
            same = false
            if (config.needReinitialization) {
              needReinitialization = true
            }
            break
          }
        }
        if (same) {
          if (newSystemPrompt != oldSystemPrompt) {
            onSystemPromptChanged(newSystemPrompt)
          }
          return@ConfigDialog
        }

        // Save the config values to Model.
        val oldConfigValues = model.configValues
        model.prevConfigValues = oldConfigValues
        model.configValues = curConfigValues
        modelManagerViewModel.updateConfigValuesUpdateTrigger()

        if (!task.handleModelConfigChangesInTask) {
          // Force to re-initialize the model with the new configs.
          if (needReinitialization) {
            modelManagerViewModel.initializeModel(
              context = context,
              task = task,
              model = model,
              force = true,
              onDone = {
                if (oldSystemPrompt != newSystemPrompt) {
                  onSystemPromptChanged(newSystemPrompt)
                }
              },
            )
          }

          // Notify.
          onConfigChanged(oldConfigValues, model.configValues)
        }
      },
      // AICore doesn't support system prompt yet.
      showSystemPromptEditorTab =
        allowEditingSystemPrompt && model.runtimeType != RuntimeType.AICORE,
      defaultSystemPrompt = task.defaultSystemPrompt,
      curSystemPrompt = curSystemPrompt,
    )
  }
}


