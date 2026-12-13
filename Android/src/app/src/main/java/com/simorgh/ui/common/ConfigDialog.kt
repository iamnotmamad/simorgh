package com.simorgh.ui.common

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.simorgh.R
import com.simorgh.data.BooleanSwitchConfig
import com.simorgh.data.BottomSheetSelectorConfig
import com.simorgh.data.BottomSheetSelectorItem
import com.simorgh.data.Config
import com.simorgh.data.ConfigKey
import com.simorgh.data.ConfigKeys
import com.simorgh.data.LabelConfig
import com.simorgh.data.NumberSliderConfig
import com.simorgh.data.SegmentedButtonConfig
import com.simorgh.data.ValueType
import com.simorgh.data.convertValueToTargetType
import com.simorgh.ui.theme.labelSmallNarrow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "AGConfigDialog"

private data class Tab(@StringRes val labelResId: Int)

private val TABS =
  listOf(
    Tab(labelResId = R.string.config_dialog_tab_model_configs),
    Tab(labelResId = R.string.config_dialog_tab_system_prompt),
  )

@Composable
private fun getConfigLabel(key: ConfigKey): String {
  return if (key.labelResId != 0) stringResource(key.labelResId) else key.label
}


/**
 * Displays a configuration dialog allowing users to modify settings through various input controls.
 */
@Composable
fun ConfigDialog(
  title: String,
  configs: List<Config>,
  initialValues: Map<String, Any>,
  onDismissed: () -> Unit,
  onOk: (values: Map<String, Any>, oldSystemPrompt: String, newSystemPrompt: String) -> Unit,
  okBtnLabel: String = stringResource(R.string.ok),
  subtitle: String = "",
  showCancel: Boolean = true,
  showSystemPromptEditorTab: Boolean = false,
  defaultSystemPrompt: String = "",
  curSystemPrompt: String = "",
) {
  val values: SnapshotStateMap<String, Any> = remember {
    mutableStateMapOf<String, Any>().apply { putAll(initialValues) }
  }
  val interactionSource = remember { MutableInteractionSource() }
  var selectedTabIndex by remember { mutableIntStateOf(0) }
  val savedSystemPrompt = remember { curSystemPrompt }
  var systemPrompt by remember { mutableStateOf(curSystemPrompt) }

  Dialog(onDismissRequest = onDismissed, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    val focusManager = LocalFocusManager.current
    Card(
      modifier =
        Modifier.fillMaxWidth(0.9f)
          .clickable(
            interactionSource = interactionSource,
            indication = null, // Disable the ripple effect
          ) {
            focusManager.clearFocus()
          }
          .shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
          .border(2.dp, getCartoonOutlineColor(), RoundedCornerShape(28.dp))
          .imePadding(),
      shape = RoundedCornerShape(28.dp),
      colors =
        CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surface,
          contentColor = MaterialTheme.colorScheme.onSurface,
        )
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Dialog title and subtitle.
        Column {
          Text(
            title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 8.dp),
          )
          // Subtitle.
          if (subtitle.isNotEmpty()) {
            Text(
              subtitle,
              style = labelSmallNarrow,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.offset(y = (-6).dp),
            )
          }
        }

        // Tab.
        if (showSystemPromptEditorTab) {
          PrimaryTabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = Color.Transparent,
            divider = {},
          ) {
            TABS.forEachIndexed { index, tab ->
              Tab(
                selected = selectedTabIndex == index,
                onClick = { selectedTabIndex = index },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                  Text(
                    stringResource(tab.labelResId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                  )
                },
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f, fill = false)) {
            if (selectedTabIndex == 0) {
              // List of config rows.
              Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                ConfigEditorsPanel(configs = configs, values = values)
              }
            } else if (selectedTabIndex == 1) {
              OutlinedTextField(
                value = systemPrompt,
                modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 300.dp),
                textStyle = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Start),
                onValueChange = { systemPrompt = it },
                shape = RoundedCornerShape(12.dp),
                placeholder = {
                  Text(
                    text = stringResource(R.string.system_prompt_placeholder),
                    modifier = Modifier.offset(y = (4).dp), // Adjust to align the cursor with the text.
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.Start,
                  )
                },
              )
            }
        }

        // Button row.
        Row(
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
        ) {
          // Restore default button to restore system prompt.
          if (showSystemPromptEditorTab && selectedTabIndex == 1) {
            OutlinedButton(
              onClick = { systemPrompt = defaultSystemPrompt },
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
              shape = CircleShape,
              border = BorderStroke(1.dp, getCartoonOutlineColor()),
              modifier = Modifier.height(32.dp)
            ) {
              Text(stringResource(R.string.restore_default), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Spacer(modifier = Modifier.weight(1f))
          }

          // Cancel button.
          if (showCancel) {
            TextButton(
              onClick = { onDismissed() },
              modifier = Modifier.padding(horizontal = 4.dp)
            ) {
              Text(stringResource(R.string.cancel), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
          }

          // Ok button
          Button(
            onClick = {
              Log.d(TAG, "Values from dialog: $values")
              onOk(values.toMap(), savedSystemPrompt, systemPrompt)
            },
            shape = CircleShape,
            border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
            modifier = Modifier.widthIn(min = 80.dp).padding(horizontal = 4.dp)
          ) {
            Text(okBtnLabel, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}

/** Composable function to display a list of config editor rows. */
@Composable
fun ConfigEditorsPanel(configs: List<Config>, values: SnapshotStateMap<String, Any>) {
  for (config in configs) {
    when (config) {
      // Label.
      is LabelConfig -> {
        LabelRow(config = config, values = values)
      }

      // Number slider.
      is NumberSliderConfig -> {
        NumberSliderRow(config = config, values = values)
      }

      // Boolean switch.
      is BooleanSwitchConfig -> {
        BooleanSwitchRow(config = config, values = values)
      }

      // Segmented button.
      is SegmentedButtonConfig -> {
        SegmentedButtonRow(config = config, values = values)
      }

      // Bottom sheet selector.
      is BottomSheetSelectorConfig -> {
        BottomSheetSelectorRow(config = config, values = values)
      }
    }
  }
}

/** Composable function for a row with a label and a value display. */
@Composable
fun LabelRow(config: LabelConfig, values: SnapshotStateMap<String, Any>) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      getConfigLabel(config.key),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    if (config.key == ConfigKeys.NAME || config.key == ConfigKeys.DESCRIPTION || config.key == ConfigKeys.TAGS) {
      androidx.compose.material3.OutlinedTextField(
        value = (values[config.key.label] as? String) ?: "",
        onValueChange = { values[config.key.label] = it },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Color(0xFFFF6D00)
        )
      )
    } else {
      Text(
        text = (values[config.key.label] as? String) ?: "",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** Helper function to format the value for text field display. */
private fun getTextFieldDisplayValue(valueType: ValueType, value: Float): String {
  return when (valueType) {
    ValueType.INT -> value.toInt().toString()
    ValueType.FLOAT,
    ValueType.DOUBLE -> String.format(Locale.getDefault(), "%.1f", value)
    else -> value.toString()
  }
}

/** Composable function for a row with a label, a slider, and a text input field. */
@Composable
fun NumberSliderRow(config: NumberSliderConfig, values: SnapshotStateMap<String, Any>) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      getConfigLabel(config.key),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      val value = (values[config.key.label] as Number).toFloat()
      var textFieldValue by remember { mutableStateOf(getTextFieldDisplayValue(config.valueType, value)) }

      // Synchronize text field value with slider value changes.
      LaunchedEffect(value) { textFieldValue = getTextFieldDisplayValue(config.valueType, value) }

      Slider(
        value = value,
        onValueChange = { newValue ->
          values[config.key.label] =
            convertValueToTargetType(value = newValue, valueType = config.valueType)
        },
        valueRange = config.sliderMin..config.sliderMax,
        modifier = Modifier.weight(1f),
      )

      val focusRequester = remember { FocusRequester() }
      var isFocused by remember { mutableStateOf(false) }

      BasicTextField(
        value = textFieldValue,
        onValueChange = { newValue ->
          // Update the local text field state.
          textFieldValue = newValue

          // Try to update the shared config value state if the input is valid.
          val parsedValue = newValue.toFloatOrNull()
          if (parsedValue != null && parsedValue in config.sliderMin..config.sliderMax) {
            values[config.key.label] =
              convertValueToTargetType(value = parsedValue, valueType = config.valueType)
          }
        },
        modifier =
          Modifier.width(64.dp)
            .height(36.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .border(
              width = 1.dp,
              color =
                if (isFocused) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
              shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 8.dp),
        textStyle =
          MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
          ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        keyboardActions =
          KeyboardActions(
            onDone = {
              // Optional: Ensure the final value is within bounds and properly formatted when done.
              val finalValue = textFieldValue.toFloatOrNull() ?: value
              val clampedValue = finalValue.coerceIn(config.sliderMin, config.sliderMax)
              values[config.key.label] =
                convertValueToTargetType(value = clampedValue, valueType = config.valueType)
              textFieldValue = getTextFieldDisplayValue(config.valueType, clampedValue)
              focusRequester.freeFocus()
            }
          ),
        decorationBox = { innerTextField ->
          Box(contentAlignment = Alignment.Center) { innerTextField() }
        },
      )
    }
  }
}

/** Composable function for a row with a label and a boolean switch. */
@Composable
fun BooleanSwitchRow(config: BooleanSwitchConfig, values: SnapshotStateMap<String, Any>) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      getConfigLabel(config.key),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Switch(
      checked = values[config.key.label] as Boolean,
      onCheckedChange = { newValue -> values[config.key.label] = newValue },
    )
  }
}

/** Composable function for a row with a label and a segmented button for selection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SegmentedButtonRow(config: SegmentedButtonConfig, values: SnapshotStateMap<String, Any>) {
  val selectedOptions: List<String> = (values[config.key.label] as? String ?: "").split(",")

  val states =
    List(config.options.size) { index -> selectedOptions.contains(config.options[index]) }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      getConfigLabel(config.key),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    MultiChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
      config.options.forEachIndexed { index, option ->
        SegmentedButton(
          checked = states[index],
          onCheckedChange = {
            if (config.allowMultiple) {
              val newSelectedOptions = selectedOptions.toMutableList()
              if (it) {
                newSelectedOptions.add(option)
              } else {
                newSelectedOptions.remove(option)
              }
              values[config.key.label] = newSelectedOptions.joinToString(",")
            } else {
              values[config.key.label] = option
            }
          },
          shape = SegmentedButtonDefaults.itemShape(index = index, count = config.options.size),
        ) {
          Text(option)
        }
      }
    }
  }
}

/** Composable function for a row with a label and a button that opens a bottom sheet selector. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetSelectorRow(
  config: BottomSheetSelectorConfig,
  values: SnapshotStateMap<String, Any>,
  showLabel: Boolean = true,
  onSelected: (BottomSheetSelectorItem) -> Unit = {},
) {
  var showSheet by remember { mutableStateOf(false) }
  val sheetState = rememberModalBottomSheetState()
  val scope = rememberCoroutineScope()

  if (config.options.isEmpty()) {
    return
  }
  var selectedOption by remember {
    mutableStateOf(config.options.find { it.label == config.defaultValue })
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (showLabel) {
      Text(
        getConfigLabel(config.key),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
          .clickable { showSheet = true }
          .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Text(
        selectedOption?.label ?: "-",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      Icon(
        Icons.Rounded.ArrowDropDown,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
      )
    }
  }

  if (showSheet) {
    ModalBottomSheet(onDismissRequest = { showSheet = false }, sheetState = sheetState) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        val titleResId = config.bottomSheetTitleResId
        if (titleResId != null) {
          Text(
            stringResource(titleResId),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 16.dp),
          )
        }

        LazyColumn {
          items(config.options) { option ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    selectedOption = option
                    values[config.key.label] = option.label
                    onSelected(option)
                    scope.launch {
                      delay(200)
                      sheetState.hide()
                    }.invokeOnCompletion {
                      if (!sheetState.isVisible) {
                        showSheet = false
                      }
                    }
                  }
                  .padding(16.dp),
            ) {
              Text(
                option.label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              if (selectedOption == option) {
                Icon(
                  Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }
    }
  }
}
