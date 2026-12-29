package com.simorgh.ui.modelmanager

// import androidx.compose.ui.tooling.preview.Preview
// import com.simorgh.ui.preview.PreviewModelManagerViewModel
// import com.simorgh.ui.preview.TASK_TEST1
// import com.simorgh.ui.theme.SimorghTheme

import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.simorgh.ui.common.ClickableLink
import com.simorgh.ui.common.RevealingText
import com.simorgh.ui.common.TaskIcon
import com.simorgh.ui.common.getTaskBgColor
import com.simorgh.ui.common.getTaskBgGradientColors
import com.simorgh.ui.common.modelitem.ModelItem
import com.simorgh.ui.common.rememberDelayedAnimationProgress
import com.simorgh.ui.theme.bodyLargeNarrow
import com.simorgh.ui.theme.headlineLargeMedium

private const val TAG = "AGModelList"
private val CONTENT_ANIMATION_OFFSET = 16.dp
private const val ANIMATION_INIT_DELAY = 80L
private const val TASK_DESCRIPTION_SECTION_ANIMATION_START = 400
private const val MODEL_LIST_ANIMATION_START = TASK_DESCRIPTION_SECTION_ANIMATION_START + 150
private const val DEFAULT_ANIMATION_DURATION = 700
private const val TASK_ICON_ANIMATION_DURATION = 1100

/** The list of models in the model manager. */
@Composable
fun ModelList(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  contentPadding: PaddingValues,
  enableAnimation: Boolean,
  onModelClicked: (Model) -> Unit,
  onBenchmarkClicked: (Model) -> Unit,
  modifier: Modifier = Modifier,
) {
  // This is just to update "models" list when task.updateTrigger is updated so that the UI can
  // be properly updated.
  val models by
    remember(task) {
      derivedStateOf {
        val trigger = task.updateTrigger.value
        if (trigger >= 0) {
          task.models.toList().filter { !it.imported }
        } else {
          listOf()
        }
      }
    }
  val importedModels by
    remember(task) {
      derivedStateOf {
        val trigger = task.updateTrigger.value
        if (trigger >= 0) {
          task.models.toList().filter { it.imported }
        } else {
          listOf()
        }
      }
    }
  val modelVariants by
    remember(task) {
      derivedStateOf {
        val trigger = task.updateTrigger.value
        if (trigger >= 0) {
          task.models
            .toList()
            .filter { it.parentModelName != null }
            .groupBy { it.parentModelName!! }
        } else {
          mapOf()
        }
      }
    }

  val listState = rememberLazyListState()

  val taskIconProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY,
        animationDurationMs = TASK_ICON_ANIMATION_DURATION,
        animationLabel = "task icon",
      )
    }

  val taskLabelProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY + 300,
        animationDurationMs = TASK_ICON_ANIMATION_DURATION,
        animationLabel = "task label",
      )
    }

  val descriptionProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY + TASK_DESCRIPTION_SECTION_ANIMATION_START,
        animationDurationMs = DEFAULT_ANIMATION_DURATION,
        animationLabel = "description",
      )
    }

  val modelListProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY + MODEL_LIST_ANIMATION_START,
        animationDurationMs = DEFAULT_ANIMATION_DURATION,
        animationLabel = "model_list",
      )
    }
  val modelItemExpandedStates = remember { mutableStateMapOf<String, Boolean>() }
  val context = LocalContext.current
  val resources = context.resources
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()

  Box(
    contentAlignment = Alignment.BottomEnd,
    modifier = Modifier.background(color = getTaskBgColor(task = task)),
  ) {
    LazyColumn(
      modifier = modifier.padding(horizontal = 16.dp),
      contentPadding = contentPadding,
      verticalArrangement = Arrangement.spacedBy(8.dp),
      state = listState,
    ) {
      // Task header area.
      item(key = "taskHeader") {
        Spacer(modifier = Modifier.height(32.dp))
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        ) {
          // Task icon.
          TaskIcon(task = task, width = 64.dp, animationProgress = taskIconProgress)

          // Task name.
          Box(
            modifier =
              Modifier.offset(x = (20f * (1f - taskIconProgress)).dp).semantics {
                contentDescription = if (task.labelRes != 0) resources.getString(task.labelRes) else task.label
              }
          ) {
            val labelText = if (task.labelRes != 0) stringResource(task.labelRes) else task.label
            RevealingText(
              text = labelText,
              style =
                headlineLargeMedium.copy(
                  brush = Brush.linearGradient(getTaskBgGradientColors(task = task))
                ),
              textAlign = TextAlign.Center,
              animationProgress = taskIconProgress,
            )
            RevealingText(
              text = labelText,
              style = headlineLargeMedium,
              textAlign = TextAlign.Center,
              animationProgress = taskLabelProgress,
            )
          }

          // Experimental pill
          if (task.experimental) {
            Box(modifier = Modifier.fillMaxWidth()) {
              Surface(
                shape = CircleShape, // This creates the "pill" effect
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier =
                  Modifier.align(Alignment.Center).graphicsLayer {
                    alpha = descriptionProgress
                    translationY = (CONTENT_ANIMATION_OFFSET * (1 - descriptionProgress)).toPx()
                  },
              ) {
                Text(
                  text = stringResource(R.string.model_list_experimental_label),
                  style = bodyLargeNarrow.copy(fontWeight = FontWeight.Bold),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
              }
            }
          }

          // Description.
          Text(
            if (task.descriptionRes != 0) stringResource(task.descriptionRes) else task.description,
            textAlign = TextAlign.Center,
            style = bodyLargeNarrow,
            modifier =
              Modifier.graphicsLayer {
                alpha = descriptionProgress
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - descriptionProgress)).toPx()
              },
          )

          // Models available.
          val modelCount = models.size + importedModels.size
          Text(
            resources.getQuantityString(R.plurals.model_list_number_of_models_available, modelCount, modelCount),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            modifier =
              Modifier.alpha(0.6f).graphicsLayer {
                alpha = descriptionProgress * 0.6f
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - descriptionProgress)).toPx()
              },
          )
        }
      }

      // Title for recommended models.
      if (!models.isEmpty()) {
        item(key = "recommendedModelsTitle") {
          Text(
            stringResource(R.string.model_list_recommended_models_title),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier =
              Modifier.padding(horizontal = 16.dp, vertical = 8.dp).graphicsLayer {
                alpha = modelListProgress
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
              },
          )
        }
      }

      // List of models within a task.
      items(items = models, key = { "catalog:${it.name}" }) { model ->
        if (model.parentModelName.isNullOrEmpty()) {
          val expanded = modelItemExpandedStates.getOrDefault(model.name, null)
          ModelItem(
            model = model,
            modelVariants = modelVariants.getOrDefault(model.name, listOf()),
            task = task,
            modelManagerViewModel = modelManagerViewModel,
            onModelClicked = onModelClicked,
            onBenchmarkClicked = onBenchmarkClicked,
            expanded = expanded,
            onExpanded = { modelItemExpandedStates[model.name] = it },
            showBenchmarkButton = true,
            downloadStatus = modelManagerUiState.modelDownloadStatus[model.name],
            modifier =
              Modifier.graphicsLayer {
                alpha = modelListProgress
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
              },
          )
        }
      }

      // Title for imported models.
      if (importedModels.isNotEmpty()) {
        item(key = "importedModelsTitle") {
          Text(
            stringResource(R.string.model_list_imported_models_title),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier =
              Modifier.padding(horizontal = 16.dp)
                .padding(top = 32.dp, bottom = 8.dp)
                .graphicsLayer {
                  alpha = modelListProgress
                  translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
                },
          )
        }
      }

      // List of imported models within a task.
      items(items = importedModels, key = { "imported:${it.name}" }) { model ->
        Box {
          ModelItem(
            model = model,
            task = task,
            modelManagerViewModel = modelManagerViewModel,
            onModelClicked = onModelClicked,
            onBenchmarkClicked = onBenchmarkClicked,
            showBenchmarkButton = true,
            downloadStatus = modelManagerUiState.modelDownloadStatus[model.name],
            modifier =
              Modifier.graphicsLayer {
                alpha = modelListProgress
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
              },
          )
        }
      }
    }

    // Gradient overlay at the bottom.
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(contentPadding.calculateBottomPadding())
          .background(
            Brush.verticalGradient(
              colors = listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainer)
            )
          )
          .align(Alignment.BottomCenter)
    )
  }
}

// @Preview(showBackground = true)
// @Composable
// fun ModelListPreview() {
//   val context = LocalContext.current

//   SimorghTheme {
//     ModelList(
//       task = TASK_TEST1,
//       modelManagerViewModel = PreviewModelManagerViewModel(context = context),
//       onModelClicked = {},
//       contentPadding = PaddingValues(all = 16.dp),
//     )
//   }
// }



