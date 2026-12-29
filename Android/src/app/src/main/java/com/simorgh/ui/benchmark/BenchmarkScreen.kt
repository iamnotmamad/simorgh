package com.simorgh.ui.benchmark

import android.os.Bundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.simorgh.SimorghEvent
import com.simorgh.R
import com.simorgh.data.Accelerator
import com.simorgh.data.Config
import com.simorgh.data.ConfigKey
import com.simorgh.data.ConfigKeys
import com.simorgh.data.Model
import com.simorgh.data.NumberSliderConfig
import com.simorgh.data.SegmentedButtonConfig
import com.simorgh.data.ValueType
import com.simorgh.data.convertValueToTargetType
import com.simorgh.firebaseAnalytics
import com.simorgh.ui.common.ConfigEditorsPanel
import com.simorgh.ui.common.SMALL_BUTTON_CONTENT_PADDING
import com.simorgh.ui.modelmanager.ModelDownloadStatusType
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.theme.customColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val SimorghOrange = Color(0xFFFF6D00)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BenchmarkScreen(
  initialModel: Model,
  modelManagerViewModel: ModelManagerViewModel,
  modifier: Modifier = Modifier,
  viewModel: BenchmarkViewModel = hiltViewModel(),
  onBackClicked: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsState()
  var enableBackButton by remember { mutableStateOf(true) }
  var showRunBenchmarkConfirmationDialog by remember { mutableStateOf(false) }
  // Recompute when the set of downloaded models changes: a download that
  // finishes in the background while this screen is open used to leave the
  // picker missing the new model until the screen was re-entered. Keying on
  // the succeeded-name set (not the whole status map) avoids recomposing on
  // every download-progress update.
  val downloadedModelNames by
    remember(modelManagerViewModel) {
        modelManagerViewModel.uiState
          .map { state ->
            state.modelDownloadStatus
              .filterValues { it.status == ModelDownloadStatusType.SUCCEEDED }
              .keys
          }
          .distinctUntilChanged()
      }
      .collectAsState(initial = emptySet())
  val downloadedLlmModelNames =
    remember(downloadedModelNames) {
      modelManagerViewModel.getAllDownloadedModels().filter { it.isLlm }.map { it.name }
    }
  var selectedModelName by remember { mutableStateOf(initialModel.name) }
  var selectedModel by
    remember(selectedModelName) {
      mutableStateOf(modelManagerViewModel.getModelByName(name = selectedModelName)!!)
    }
  val filteredResults = remember { mutableStateListOf<BenchmarkResultInfo>() }
  val configs =
    remember(selectedModel) {
      mutableStateListOf<Config>().apply {
        add(
          SegmentedButtonConfig(
            key = ConfigKeys.ACCELERATOR,
            defaultValue = selectedModel.accelerators.getOrNull(0)?.label ?: Accelerator.CPU.label,
            options = selectedModel.accelerators.map { it.label },
            allowMultiple = false,
          )
        )
        add(
          // An imported model can carry a small max-token value (the import
          // slider goes down to 100, older records may hold 0); a default of
          // 256 above sliderMax, or sliderMax below sliderMin, makes the
          // Compose Slider throw and crashes the benchmark screen.
          NumberSliderConfig(
            key = ConfigKeys.PREFILL_TOKENS,
            sliderMin = 16f,
            sliderMax = maxOf(16f, selectedModel.llmMaxToken.toFloat()),
            defaultValue = minOf(256f, maxOf(16f, selectedModel.llmMaxToken.toFloat())),
            valueType = ValueType.INT,
          )
        )
        add(
          NumberSliderConfig(
            key = ConfigKeys.DECODE_TOKENS,
            sliderMin = 16f,
            sliderMax = 1024f,
            defaultValue = 256f,
            valueType = ValueType.INT,
          )
        )
        add(
          NumberSliderConfig(
            key = ConfigKeys.NUMBER_OF_RUNS,
            sliderMin = 1f,
            sliderMax = 10f,
            defaultValue = 3f,
            valueType = ValueType.INT,
          )
        )
      }
    }

  val values: SnapshotStateMap<String, Any> =
    remember(configs) {
      mutableStateMapOf<String, Any>().apply {
        for (config in configs) {
          put(config.key.label, config.defaultValue)
        }
      }
    }

  val sumOfPrefillAndDecodeTokens =
    getIntConfigValue(values = values, key = ConfigKeys.PREFILL_TOKENS) +
      getIntConfigValue(values = values, key = ConfigKeys.DECODE_TOKENS)
  val maxToken = selectedModel.llmMaxToken

  // Update filteredResults when selected model is changed.
  LaunchedEffect(selectedModelName, uiState.results) {
    filteredResults.clear()
    filteredResults.addAll(
      uiState.results.filter {
        it.benchmarkResult.llmResult?.baiscInfo?.modelName == selectedModelName
      }
    )
  }

  Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    // Benchmark configs.
    Scaffold(
      topBar = {
        CenterAlignedTopAppBar(
          // Title icon and label.
          title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                stringResource(R.string.benchmark_model),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
              )
              BenchmarkModelPicker(
                selectedModelName = selectedModelName,
                modelNames = downloadedLlmModelNames,
                titleResId = R.string.select_downloaded_model,
                onSelected = { selectedModelName = it },
              )
            }
          },
          // The back button.
          navigationIcon = {
            IconButton(onClick = onBackClicked, enabled = enableBackButton) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_navigate_back_icon),
              )
            }
          },
          actions = { Spacer(modifier = Modifier.size(48.dp)) },
        )
      },
      containerColor = MaterialTheme.colorScheme.background,
      modifier = Modifier.imePadding(),
    ) { innerPadding ->
      Box(
        modifier = Modifier.padding(innerPadding).fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
      ) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
          // Config items.
          Surface(
            modifier = Modifier.weight(1f).fillMaxWidth().shadow(8.dp, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.5.dp, getCartoonOutlineColor())
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
              ConfigEditorsPanel(configs = configs, values = values)

              // Info text on the limit of the sum of prefill and decode tokens.
              Text(
                stringResource(
                  R.string.benchmark_tokens_limit_message,
                  sumOfPrefillAndDecodeTokens,
                  maxToken,
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color =
                  if (sumOfPrefillAndDecodeTokens > maxToken)
                    MaterialTheme.customColors.warningTextColor
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          // Buttons.
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(bottom = 8.dp).fillMaxWidth(),
          ) {
            // View results.
            OutlinedButton(
              enabled = filteredResults.isNotEmpty(),
              onClick = {
                viewModel.setShowResultsViewer(showResultsViewer = true)
                firebaseAnalytics?.logEvent(
                  SimorghEvent.BUTTON_CLICKED.id,
                  Bundle().apply {
                    putString("event_type", "view_benchmark_results")
                    putString("model_id", selectedModelName)
                  },
                )
              },
              modifier = Modifier.weight(1f).height(56.dp),
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(1.5.dp, getCartoonOutlineColor())
            ) {
              Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.view_results), fontWeight = FontWeight.Black)
            }
            // Run benchmark.
            Button(
              enabled = sumOfPrefillAndDecodeTokens <= maxToken,
              onClick = {
                modelManagerViewModel.getModelByName(name = selectedModelName)?.let { model ->
                  showRunBenchmarkConfirmationDialog = true
                }
              },
              modifier = Modifier.weight(1f).height(56.dp),
              shape = RoundedCornerShape(16.dp),
              colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange),
              border = BorderStroke(1.5.dp, getCartoonOutlineColor())
            ) {
              Icon(Icons.Rounded.BarChart, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.benchmark), fontWeight = FontWeight.Black)
            }
          }
        }
      }
    }

    // Results viewer.
    AnimatedVisibility(
      visible = uiState.showResultsViewer,
      enter = slideInVertically(initialOffsetY = { fullHeight -> fullHeight }) + fadeIn(),
      exit = slideOutVertically(targetOffsetY = { fullHeight -> fullHeight }) + fadeOut(),
    ) {
      BenchmarkResultsViewer(
        initialModelName = selectedModelName,
        modelManagerViewModel = modelManagerViewModel,
        viewModel = viewModel,
        onClose = { viewModel.setShowResultsViewer(showResultsViewer = false) },
      )
    }
  }

  // Confirmation dialog for running benchmark.
  if (showRunBenchmarkConfirmationDialog) {
    AlertDialog(
      title = { Text(stringResource(R.string.run_benchmark), fontWeight = FontWeight.Black) },
      text = { Text(stringResource(R.string.run_benchmark_confirmation_msg), fontWeight = FontWeight.Medium) },
      onDismissRequest = { showRunBenchmarkConfirmationDialog = false },
      shape = RoundedCornerShape(28.dp),
      containerColor = MaterialTheme.colorScheme.surface,
      modifier = Modifier.border(1.5.dp, getCartoonOutlineColor(), RoundedCornerShape(28.dp)),
      dismissButton = {
        OutlinedButton(
          onClick = { showRunBenchmarkConfirmationDialog = false },
          contentPadding = SMALL_BUTTON_CONTENT_PADDING,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.2.dp, getCartoonOutlineColor())
        ) {
          Text(stringResource(R.string.cancel), fontWeight = FontWeight.Bold)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.runBenchmark(
              model = selectedModel,
              accelerator = getStringConfigValue(values = values, key = ConfigKeys.ACCELERATOR),
              prefillTokens = getIntConfigValue(values = values, key = ConfigKeys.PREFILL_TOKENS),
              decodeTokens = getIntConfigValue(values = values, key = ConfigKeys.DECODE_TOKENS),
              runCount = getIntConfigValue(values = values, key = ConfigKeys.NUMBER_OF_RUNS),
            )
            firebaseAnalytics?.logEvent(
              SimorghEvent.BUTTON_CLICKED.id,
              Bundle().apply {
                putString("event_type", "run_benchmark")
                putString("model_id", selectedModelName)
              },
            )
            showRunBenchmarkConfirmationDialog = false
          },
          contentPadding = SMALL_BUTTON_CONTENT_PADDING,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange),
          border = BorderStroke(1.2.dp, getCartoonOutlineColor())
        ) {
          Text(stringResource(R.string.continue_button_label), fontWeight = FontWeight.Black)
        }
      },
    )
  }
}

internal fun getStringConfigValue(values: Map<String, Any>, key: ConfigKey): String {
  return convertValueToTargetType(value = values.get(key.label) ?: "", valueType = ValueType.STRING)
    as String
}

internal fun getIntConfigValue(values: Map<String, Any>, key: ConfigKey): Int {
  return convertValueToTargetType(value = values.get(key.label) ?: 0, valueType = ValueType.INT)
    as Int
}
