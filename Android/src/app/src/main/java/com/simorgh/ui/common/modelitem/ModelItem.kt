package com.simorgh.ui.common.modelitem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simorgh.R
import com.simorgh.ui.common.getCartoonOutlineColor
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatus
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.RuntimeType
import com.simorgh.data.Task
import com.simorgh.ui.common.MarkdownText
import com.simorgh.ui.common.tos.TosViewModel
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.theme.bodyMediumMedium
import com.simorgh.ui.theme.customColors

/**
 * Composable function to display a model item in the model manager list.
 *
 * This function renders a card representing a model, displaying its task icon, name, download
 * status, and providing action buttons. It supports expanding to show a model description and
 * buttons for learning more (opening a URL) and downloading/trying the model.
 */
@Composable
fun ModelItem(
  model: Model,
  task: Task?,
  modelManagerViewModel: ModelManagerViewModel,
  onModelClicked: (Model) -> Unit,
  onBenchmarkClicked: (Model) -> Unit,
  modifier: Modifier = Modifier,
  expanded: Boolean? = null,
  defaultExpanded: Boolean = false,
  showDeleteButton: Boolean = true,
  canExpand: Boolean = true,
  showBenchmarkButton: Boolean = false,
  onExpanded: (Boolean) -> Unit = {},
  modelVariants: List<Model> = listOf(),
  tosViewModel: TosViewModel? = null,
  downloadStatus: ModelDownloadStatus? = null,
  variantDownloadStatuses: Map<String, ModelDownloadStatus> = emptyMap(),
) {
  val resolvedDownloadStatus = downloadStatus
  val isBestOverall = remember(model.name, task?.id) { model.bestForTaskIds.contains(task?.id ?: "") }
  var isExpanded by remember { mutableStateOf(expanded ?: (defaultExpanded || isBestOverall)) }

  val isDownloadFailed = resolvedDownloadStatus?.status == ModelDownloadStatusType.FAILED
  val isAicore = model.runtimeType == RuntimeType.AICORE

  val interactionSource = remember { MutableInteractionSource() }
  val rippleIndication = ripple(bounded = true)

  val boxModifier = modifier
    .fillMaxWidth()
    .shadow(elevation = 8.dp, shape = RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
    .clip(RoundedCornerShape(size = 24.dp))
    .background(color = MaterialTheme.colorScheme.surfaceContainerHigh)
    .border(width = 2.dp, color = getCartoonOutlineColor(), shape = RoundedCornerShape(24.dp))
    .animateContentSize(
        animationSpec = tween(durationMillis = 200)
    )
    .then(
      if (canExpand) {
        Modifier.clickable(
          onClick = {
            if (!model.imported) {
              isExpanded = !isExpanded
              onExpanded(isExpanded)
            } else if (!showBenchmarkButton) {
              onModelClicked(model)
            }
          },
          interactionSource = interactionSource,
          indication = rippleIndication,
        )
      } else {
        Modifier
      }
    )

  Box(modifier = boxModifier) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier.semantics { isTraversalGroup = true },
        contentAlignment = Alignment.CenterStart,
      ) {
        ModelNameAndStatus(
          model = model,
          task = task,
          downloadStatus = resolvedDownloadStatus,
          isExpanded = isExpanded,
          modifier = Modifier.fillMaxWidth(),
          showModelSizeAndDownloadProgressLabel = modelVariants.isEmpty(),
        )
        // Model action menu (benchmark, delete), and button to expand/collapse button at the right.
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.align(Alignment.TopEnd)) {
          val isWebImport = model.imported && model.url.isNotEmpty()
          if (modelVariants.isEmpty()) {
            ModelItemActionMenu(
              model = model,
              modelManagerViewModel = modelManagerViewModel,
              showBenchmarkButton =
                showBenchmarkButton && resolvedDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED,
              showDeleteButton =
                showDeleteButton && model.localFileRelativeDirPathOverride.isEmpty() && !isAicore,
              onBenchmarkClicked = { onBenchmarkClicked(model) },
              modifier = Modifier.offset(y = (-12).dp),
            )
          }
          if (!model.imported) {
            Icon(
              if (isExpanded) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore,
              contentDescription =
                stringResource(
                  if (isExpanded) R.string.cd_collapse_icon else R.string.cd_expand_icon
                ),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.alpha(0.6f),
            )
          }
        }
      }
      if (model.tags.isNotEmpty()) {
        ModelTags(tags = model.tags)
      }
      
      AnimatedVisibility(
        visible = isExpanded,
        enter =
          expandVertically(
            animationSpec = tween(durationMillis = 200)
          ) + fadeIn(),
        exit =
          shrinkVertically(
            animationSpec = tween(durationMillis = 200)
          ) + fadeOut()
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
          val isFarsi = LocalContext.current.resources.configuration.locales[0].language == "fa"
          val description = remember(model.name, isFarsi) {
            if (model.infoRes != 0) {
              null // Will use stringResource
            } else if (isFarsi && model.infoFa.isNotEmpty()) {
              model.infoFa
            } else {
              model.info
            }
          }
          val finalDescription = if (model.infoRes != 0) stringResource(model.infoRes) else description ?: ""

          if (finalDescription.isNotEmpty()) {
            MarkdownText(
              finalDescription,
              smallFontSize = true,
              textColor = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 12.dp),
            )
          }

          val englishOnly = remember(model.name, model.llmSupportEnglishOnly) { model.isEnglishOnly() }
          if (englishOnly) {
            Text(
              stringResource(R.string.model_english_only_warning),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
          if (isAicore && isDownloadFailed) {
            AICoreAccessPanel()
          }
        }
      }

      // Show a single download panel if there are no variants.
      if (modelVariants.isEmpty()) {
        DownloadModelPanel(
          task = task,
          model = model,
          downloadStatus = resolvedDownloadStatus?.status,
          downloadProgress = calculateDownloadProgress(downloadStatus = resolvedDownloadStatus),
          modifier =
            Modifier.fillMaxWidth().padding(top = if (isExpanded) 12.dp else 0.dp),
          modelManagerViewModel = modelManagerViewModel,
          isExpanded = isExpanded,
          onTryItClicked = { onModelClicked(model) },
          tosViewModel = tosViewModel,
        )
      }
      // Show a list of variants with their name, status, and download panels.
      else {
        Column(
          modifier = Modifier.padding(top = if (isExpanded) 12.dp else 0.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          for (variantModel in listOf(model) + modelVariants) {
            val variantDownloadStatus = variantDownloadStatuses[variantModel.name]

            val isNotDownloaded =
              variantDownloadStatus?.status == ModelDownloadStatusType.NOT_DOWNLOADED

            val isDownloaded = variantDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED

            val showColumnLayout = (!isNotDownloaded && !isDownloaded) || isExpanded

            val containerModifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(vertical = 12.dp, horizontal = 16.dp)

            if (showColumnLayout) {
              Column(modifier = containerModifier) {
                ModelVariantHeader(
                  variantModel = variantModel,
                  task = task,
                  downloadStatus = variantDownloadStatus,
                  isExpanded = isExpanded,
                  modelManagerViewModel = modelManagerViewModel,
                  showBenchmarkButton = showBenchmarkButton,
                  showDeleteButton = showDeleteButton,
                  onBenchmarkClicked = onBenchmarkClicked,
                  modifier = Modifier.fillMaxWidth(),
                )
                DownloadModelPanel(
                  task = task,
                  model = variantModel,
                  downloadStatus = variantDownloadStatus?.status,
                  downloadProgress =
                    calculateDownloadProgress(downloadStatus = variantDownloadStatus),
                  modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                  modelManagerViewModel = modelManagerViewModel,
                  isExpanded = isExpanded,
                  onTryItClicked = { onModelClicked(variantModel) },
                  downloadButtonBackgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
              }
            } else {
              Row(
                modifier = containerModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                ModelVariantHeader(
                  variantModel = variantModel,
                  task = task,
                  downloadStatus = variantDownloadStatus,
                  isExpanded = isExpanded,
                  modelManagerViewModel = modelManagerViewModel,
                  showBenchmarkButton = showBenchmarkButton,
                  showDeleteButton = showDeleteButton,
                  onBenchmarkClicked = onBenchmarkClicked,
                  modifier = Modifier.weight(1f),
                )
                DownloadModelPanel(
                  task = task,
                  model = variantModel,
                  downloadStatus = variantDownloadStatus?.status,
                  downloadProgress =
                    calculateDownloadProgress(downloadStatus = variantDownloadStatus),
                  modifier = Modifier.padding(start = 8.dp),
                  modelManagerViewModel = modelManagerViewModel,
                  isExpanded = isExpanded,
                  onTryItClicked = { onModelClicked(variantModel) },
                  downloadButtonBackgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Composable for displaying the header of a model variant item, including name, status, and action
 * menu.
 */
@Composable
fun ModelVariantHeader(
  variantModel: Model,
  task: Task?,
  downloadStatus: ModelDownloadStatus?,
  isExpanded: Boolean,
  modelManagerViewModel: ModelManagerViewModel,
  showBenchmarkButton: Boolean,
  showDeleteButton: Boolean,
  onBenchmarkClicked: (Model) -> Unit,
  modifier: Modifier = Modifier,
  labelModifier: Modifier = Modifier,
  menuModifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = labelModifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
      // Name.
      Text(
        text = variantModel.variantLabel ?: variantModel.name,
        style = bodyMediumMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp, stepSize = 1.sp),
      )
      // Status.
      ModelStatusDetails(
        model = variantModel,
        task = task,
        downloadStatus = downloadStatus,
        isExpanded = isExpanded,
      )
      if (variantModel.tags.isNotEmpty()) {
        ModelTags(tags = variantModel.tags, modifier = Modifier.padding(top = 4.dp))
      }
    }
    // Model action menu (benchmark, delete)
    val isWebImport = variantModel.imported && variantModel.url.isNotEmpty()
    if (downloadStatus?.status == ModelDownloadStatusType.SUCCEEDED || isWebImport) {
      ModelItemActionMenu(
        model = variantModel,
        modelManagerViewModel = modelManagerViewModel,
        showBenchmarkButton =
          showBenchmarkButton && downloadStatus?.status == ModelDownloadStatusType.SUCCEEDED,
        showDeleteButton =
          showDeleteButton &&
            variantModel.localFileRelativeDirPathOverride.isEmpty() &&
            variantModel.runtimeType != RuntimeType.AICORE,
        onBenchmarkClicked = { onBenchmarkClicked(variantModel) },
        modifier = menuModifier.offset(y = (-12).dp),
      )
    }
  }
}

/** A reusable composable for displaying an action menu for a model item. */
@Composable
fun ModelItemActionMenu(
  model: Model,
  modelManagerViewModel: ModelManagerViewModel,
  showBenchmarkButton: Boolean,
  onBenchmarkClicked: () -> Unit,
  showDeleteButton: Boolean,
  modifier: Modifier = Modifier,
) {
  var showMenu by remember { mutableStateOf(false) }
  var showConfirmDeleteDialog by remember { mutableStateOf(false) }
  var showEditDialog by remember { mutableStateOf(false) }

  Box(modifier = modifier) {
    IconButton(onClick = { showMenu = true }) {
      Icon(
        Icons.Default.MoreVert,
        contentDescription = stringResource(R.string.cd_more_options),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
      // Metadata edits are only persisted for imported models (the catalog
      // entry is rebuilt from the allowlist on every launch), so offering
      // Edit for a catalog model showed a save that silently reverted on
      // restart -- and its in-memory copy diverged from the selected model.
      if (model.imported) {
      DropdownMenuItem(
        text = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Edit, contentDescription = null)
            Text(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "ویرایش مدل" else "Edit Model")
          }
        },
        onClick = {
          showMenu = false
          showEditDialog = true
        },
      )
      }
      if (showBenchmarkButton) {
        DropdownMenuItem(
          text = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Outlined.BarChart, contentDescription = null)
              Text(stringResource(R.string.benchmark))
            }
          },
          onClick = {
            onBenchmarkClicked()
            showMenu = false
          },
        )
      }
      if (showDeleteButton) {
        DropdownMenuItem(
          text = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Outlined.Delete, contentDescription = null)
              Text(stringResource(R.string.delete))
            }
          },
          onClick = {
            showMenu = false
            showConfirmDeleteDialog = true
          },
        )
      }
    }
    if (showConfirmDeleteDialog) {
      ConfirmDeleteModelDialog(
        model = model,
        onConfirm = {
          modelManagerViewModel.deleteModel(model = model)
          showConfirmDeleteDialog = false
        },
        onDismiss = { showConfirmDeleteDialog = false },
      )
    }
    if (showEditDialog) {
      var editName by remember { mutableStateOf(model.displayName) }
      var editDescription by remember { mutableStateOf(model.info) }
      var editTranslation by remember { mutableStateOf(model.llmSupportTranslate) }
      
      val predefinedTags = listOf("سبک", "سنگین", "کدنویسی", "چند زبانه", "ترجمه", "بینایی", "شنوایی", "ابزار محور")
      var selectedTags by remember { mutableStateOf(model.tags.toSet()) }
      var customTagInput by remember { mutableStateOf("") }
      val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

      AlertDialog(
        onDismissRequest = { showEditDialog = false },
        title = { Text(if (isRtl) "ویرایش مدل" else "Edit Model", fontWeight = FontWeight.Bold) },
        text = {
          Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            OutlinedTextField(
              value = editName,
              onValueChange = { editName = it },
              label = { Text(if (isRtl) "نام نمایشی" else "Display Name") },
              modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
              value = editDescription,
              onValueChange = { editDescription = it },
              label = { Text(if (isRtl) "توضیحات" else "Description") },
              modifier = Modifier.fillMaxWidth()
            )
            
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(if (isRtl) "پشتیبانی از ترجمه" else "Support Translation")
              Switch(
                checked = editTranslation,
                onCheckedChange = { editTranslation = it }
              )
            }

            Text(if (isRtl) "تگ‌های مدل:" else "Model Tags:", fontWeight = FontWeight.Bold)
            androidx.compose.foundation.layout.FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              predefinedTags.forEach { tag ->
                val isSelected = selectedTags.contains(tag)
                FilterChip(
                  selected = isSelected,
                  onClick = {
                    selectedTags = if (isSelected) selectedTags - tag else selectedTags + tag
                  },
                  label = { Text(tag) }
                )
              }
              selectedTags.filter { !predefinedTags.contains(it) }.forEach { tag ->
                val (bgColor, txtColor) = getPastelColorForTag(tag)
                InputChip(
                  selected = true,
                  onClick = { selectedTags = selectedTags - tag },
                  label = { Text(tag, color = txtColor, fontWeight = FontWeight.Bold) },
                  colors = androidx.compose.material3.InputChipDefaults.inputChipColors(containerColor = bgColor),
                  trailingIcon = { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(12.dp), tint = txtColor) }
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedTextField(
                value = customTagInput,
                onValueChange = { customTagInput = it },
                label = { Text(if (isRtl) "تگ جدید" else "New Tag") },
                modifier = Modifier.weight(1f),
                singleLine = true
              )
              Button(
                onClick = {
                  if (customTagInput.isNotBlank()) {
                    selectedTags = selectedTags + customTagInput.trim()
                    customTagInput = ""
                  }
                }
              ) {
                Text(if (isRtl) "افزودن" else "Add")
              }
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              modelManagerViewModel.updateModelMetadata(
                modelName = model.name,
                newDisplayName = editName,
                newTags = selectedTags.toList(),
                newDescription = editDescription,
                newSupportTranslation = editTranslation
              )
              showEditDialog = false
            }
          ) {
            Text(if (isRtl) "ذخیره" else "Save")
          }
        },
        dismissButton = {
          TextButton(onClick = { showEditDialog = false }) {
            Text(if (isRtl) "انصراف" else "Cancel")
          }
        }
      )
    }

  }
}

fun calculateDownloadProgress(downloadStatus: ModelDownloadStatus?): Float {
  val receivedBytes = downloadStatus?.receivedBytes ?: 0L
  val totalBytes = downloadStatus?.totalBytes ?: 0L
  if (totalBytes <= 0L) return 0f
  // Catalog sizes can be smaller than the real file; never show >100%.
  return (receivedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

fun getPastelColorForTag(tag: String): Pair<Color, Color> {
  val hash = kotlin.math.abs(tag.hashCode().toLong())
  val hue = (hash % 360).toFloat()
  val backgroundColor = Color.hsl(hue = hue, saturation = 0.55f, lightness = 0.88f)
  val textColor = Color.hsl(hue = hue, saturation = 0.75f, lightness = 0.22f)
  return Pair(backgroundColor, textColor)
}

private data class TagStyle(val backgroundColor: Color?, val textColor: Color?, val stringRes: Int)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelTags(tags: List<String>, modifier: Modifier = Modifier) {
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    tags.forEach { tag ->
      val tagStyle = remember(tag) {
        when (tag.lowercase()) {
          "lightweight", "سبک" -> TagStyle(Color(0xFFE8F5E9), Color(0xFF2E7D32), R.string.tag_lightweight)
          "heavyweight", "سنگین" -> TagStyle(Color(0xFFFFEBEE), Color(0xFFC62828), R.string.tag_heavyweight)
          "coding", "کدنویسی" -> TagStyle(Color(0xFFE3F2FD), Color(0xFF1565C0), R.string.tag_coding)
          "multilingual", "چند زبانه" -> TagStyle(Color(0xFFF3E5F5), Color(0xFF7B1FA2), R.string.tag_multilingual)
          "translation", "ترجمه" -> TagStyle(Color(0xFFFFF3E0), Color(0xFFEF6C00), R.string.tag_translation)
          "vision", "بینایی" -> TagStyle(Color(0xFFE0F7FA), Color(0xFF00838F), R.string.tag_vision)
          "audio", "شنوایی" -> TagStyle(Color(0xFFFCE4EC), Color(0xFFAD1457), R.string.tag_audio)
          "tool_use", "ابزار محور" -> TagStyle(Color(0xFFE0F2F1), Color(0xFF00695C), R.string.tag_tool_use)
          else -> {
            val (bg, txt) = getPastelColorForTag(tag)
            TagStyle(bg, txt, 0)
          }
        }
      }
      val backgroundColor = tagStyle.backgroundColor ?: MaterialTheme.colorScheme.secondaryContainer
      val textColor = tagStyle.textColor ?: MaterialTheme.colorScheme.onSecondaryContainer
      val stringRes = tagStyle.stringRes

      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .border(1.dp, getCartoonOutlineColor(), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
      ) {
        Text(
          text = if (stringRes != 0) stringResource(stringRes) else tag,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Black),
          color = textColor,
        )
      }
    }
  }
}


