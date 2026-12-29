package com.simorgh.customtasks.mobileactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.simorgh.R
import com.simorgh.data.Task
import com.simorgh.ui.common.getTaskBgGradientColors
import com.simorgh.ui.modelmanager.ModelManagerViewModel

@Composable
fun TranslateScreen(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  viewModel: TranslateViewModel = hiltViewModel(),
  bottomPadding: Dp,
  setAppBarControlsDisabled: (Boolean) -> Unit,
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val selectedModel = modelManagerUiState.selectedModel
  val uiState by viewModel.uiState.collectAsState()
  val taskColor = getTaskBgGradientColors(task = task)[1]
  val clipboardManager = LocalClipboardManager.current

  setAppBarControlsDisabled(!modelManagerUiState.isModelInitialized(model = selectedModel) || uiState.processing)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .padding(horizontal = 16.dp)
      .padding(bottom = bottomPadding)
      .imePadding()
      .verticalScroll(rememberScrollState())
  ) {
    if (!modelManagerUiState.isModelInitialized(model = selectedModel)) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = taskColor)
      }
    } else {
      // Input Section
      LanguageSelectorRow(
        label = stringResource(R.string.translate_input_language_label),
        selectedLanguage = uiState.inputLanguage,
        onLanguageSelected = { viewModel.setInputLanguage(it) },
        placeholder = stringResource(R.string.translate_select_language_default)
      )

      Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
          value = uiState.inputText,
          onValueChange = { viewModel.setInputText(it) },
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 150.dp),
          placeholder = { Text(stringResource(R.string.chat_textinput_placeholder)) },
          shape = RoundedCornerShape(12.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = taskColor,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
          )
        )
        
        // Paste Button
        IconButton(
          onClick = {
            clipboardManager.getText()?.let { viewModel.setInputText(it.text) }
          },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(4.dp)
        ) {
          Icon(
            Icons.Outlined.ContentPaste,
            contentDescription = stringResource(R.string.cd_pick_file),
            tint = taskColor.copy(alpha = 0.7f)
          )
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 24.dp))

      // Output Section
      LanguageSelectorRow(
        label = stringResource(R.string.translate_output_language_label),
        selectedLanguage = uiState.outputLanguage,
        onLanguageSelected = { viewModel.setOutputLanguage(it) },
        placeholder = stringResource(R.string.translate_select_output_language),
        allowAuto = false
      )

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 150.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.surfaceContainerLow)
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
          .padding(16.dp)
      ) {
        if (uiState.processing && uiState.translatedText.isEmpty()) {
          CircularProgressIndicator(
            modifier = Modifier.size(24.dp).align(Alignment.Center),
            color = taskColor,
            strokeWidth = 2.dp
          )
        } else {
          Text(
            text = uiState.translatedText,
            style = MaterialTheme.typography.bodyLarge,
            color = if (uiState.translatedText.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 40.dp) // Space for copy button
          )
        }

        // Copy Button
        if (uiState.translatedText.isNotEmpty()) {
          IconButton(
            onClick = {
              clipboardManager.setText(AnnotatedString(uiState.translatedText))
            },
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(4.dp)
          ) {
            Icon(
              Icons.Outlined.ContentCopy,
              contentDescription = stringResource(R.string.copy),
              tint = taskColor.copy(alpha = 0.7f)
            )
          }
        }
      }

      if (uiState.error.isNotEmpty()) {
        Text(
          text = uiState.error,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(top = 16.dp)
        )
      }

      Spacer(modifier = Modifier.height(24.dp))

      // Translate Button
      Button(
        onClick = { viewModel.translate(selectedModel) },
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = taskColor),
        enabled = !uiState.processing && uiState.inputText.isNotBlank()
      ) {
        if (uiState.processing) {
          CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            color = Color.White,
            strokeWidth = 2.dp
          )
        } else {
          Text(
            text = stringResource(R.string.translate_button_label),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold
          )
        }
      }
      
      Spacer(modifier = Modifier.height(24.dp))
    }
  }
}

@Composable
fun LanguageSelectorRow(
  label: String,
  selectedLanguage: String,
  onLanguageSelected: (String) -> Unit,
  placeholder: String,
  allowAuto: Boolean = true
) {
  var expanded by remember { mutableStateOf(false) }
  
  // Localized language list
  val languages = listOf(
    stringResource(R.string.lang_auto) to "Auto",
    stringResource(R.string.lang_english) to "English",
    stringResource(R.string.lang_persian) to "Persian",
    stringResource(R.string.lang_spanish) to "Spanish",
    stringResource(R.string.lang_french) to "French",
    stringResource(R.string.lang_german) to "German",
    stringResource(R.string.lang_chinese) to "Chinese",
    stringResource(R.string.lang_japanese) to "Japanese",
    stringResource(R.string.lang_arabic) to "Arabic",
    stringResource(R.string.lang_russian) to "Russian",
    stringResource(R.string.lang_italian) to "Italian",
    stringResource(R.string.lang_korean) to "Korean",
    stringResource(R.string.lang_turkish) to "Turkish"
  ).filter { allowAuto || it.second != "Auto" }

  val currentDisplayLanguage = languages.find { it.second == selectedLanguage }?.first ?: selectedLanguage

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold
    )
    
    Box {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.surfaceContainer)
          .clickable { expanded = true }
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (selectedLanguage == "Auto") placeholder else currentDisplayLanguage,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          modifier = Modifier.widthIn(max = 200.dp)
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
      }
      
      DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false }
      ) {
        languages.forEach { (displayName, internalName) ->
          DropdownMenuItem(
            text = { Text(displayName) },
            onClick = {
              onLanguageSelected(internalName)
              expanded = false
            }
          )
        }
      }
    }
  }
}


