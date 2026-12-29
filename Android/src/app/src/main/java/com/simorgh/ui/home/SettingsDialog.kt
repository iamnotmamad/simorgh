package com.simorgh.ui.home

import android.app.UiModeManager
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.os.LocaleListCompat
import com.simorgh.BuildConfig
import com.simorgh.R
import com.simorgh.proto.Theme
import com.simorgh.ui.common.getCartoonOutlineColor
import com.simorgh.ui.common.tos.AppTosDialog
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.theme.ThemeSettings
import com.simorgh.ui.theme.labelSmallNarrow

private val THEME_OPTIONS = listOf(Theme.THEME_AUTO, Theme.THEME_LIGHT, Theme.THEME_DARK)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
  curThemeOverride: Theme,
  modelManagerViewModel: ModelManagerViewModel,
  onDismissed: () -> Unit,
  onAboutUsClicked: () -> Unit,
) {
  var selectedTheme by remember { mutableStateOf(curThemeOverride) }
  val interactionSource = remember { MutableInteractionSource() }
  var showTos by remember { mutableStateOf(false) }
  var showRateApp by remember { mutableStateOf(false) }

  Dialog(onDismissRequest = onDismissed) {
    val focusManager = LocalFocusManager.current
    Card(
      modifier =
        Modifier.fillMaxWidth().clickable(
          interactionSource = interactionSource,
          indication = null, // Disable the ripple effect
        ) {
          focusManager.clearFocus()
        },
      shape = RoundedCornerShape(28.dp),
      border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
      Box {
        Column(
          modifier = Modifier.padding(24.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // Dialog title and subtitle.
          Column {
            Text(
              stringResource(R.string.settings_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Black,
              modifier = Modifier.padding(bottom = 8.dp),
            )
            // Subtitle.
            Text(
              stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
              style = labelSmallNarrow,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.offset(y = (-6).dp),
            )
          }

          Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            val context = LocalContext.current
            // Language switcher.
            Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
              Text(
                stringResource(R.string.language_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                modifier = Modifier.padding(bottom = 8.dp)
              )
              
              var expanded by remember { mutableStateOf(false) }
              val currentLanguage = AppCompatDelegate.getApplicationLocales().toLanguageTags()
              val languages = listOf("en" to R.string.lang_english, "fa" to R.string.lang_persian)
              
              val selectedLang = languages.find { (tag, _) ->
                if (currentLanguage.isEmpty()) {
                  val systemLang = context.resources.configuration.locales[0].language
                  if (systemLang == "fa") tag == "fa" else tag == "en"
                } else {
                  currentLanguage.startsWith(tag)
                }
              } ?: languages[0]

              Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedCard(
                  modifier = Modifier
                    .size(80.dp)
                    .clickable { expanded = true },
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.2.dp, getCartoonOutlineColor())
                ) {
                  Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Language,
                      contentDescription = null,
                      modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = if (selectedLang.first == "en") "EN" else "FA",
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                  }
                }
                
                DropdownMenu(
                  expanded = expanded,
                  onDismissRequest = { expanded = false },
                ) {
                  languages.forEach { (tag, labelRes) ->
                    DropdownMenuItem(
                      text = { Text(stringResource(labelRes)) },
                      onClick = {
                        val appLocale: LocaleListCompat = LocaleListCompat.forLanguageTags(tag)
                        AppCompatDelegate.setApplicationLocales(appLocale)
                        expanded = false
                      }
                    )
                  }
                }
              }
            }

            // Theme switcher.
            Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
              Text(
                stringResource(R.string.theme_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                modifier = Modifier.padding(bottom = 8.dp)
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                THEME_OPTIONS.forEach { theme ->
                  val isSelected = theme == selectedTheme
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .height(44.dp)
                      .clip(CircleShape)
                      .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                      )
                      .border(
                        if (isSelected) BorderStroke(1.5.dp, getCartoonOutlineColor())
                        else BorderStroke(0.dp, Color.Transparent),
                        CircleShape
                      )
                      .clickable {
                        selectedTheme = theme
                        ThemeSettings.themeOverride.value = theme
                        modelManagerViewModel.saveThemeOverride(theme)
                        // UiModeManager.setApplicationNightMode is API 31+; minSdk is 28,
                        // so calling it unguarded crashed with NoSuchMethodError on
                        // Android 9-11 as soon as a theme option was tapped. The Compose
                        // theme already follows ThemeSettings.themeOverride above; this
                        // call only syncs the system per-app night mode where available.
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                          val uiModeManager =
                            context.applicationContext.getSystemService(Context.UI_MODE_SERVICE)
                              as UiModeManager
                          when (theme) {
                            Theme.THEME_AUTO -> uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
                            Theme.THEME_LIGHT -> uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_NO)
                            Theme.THEME_DARK -> uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_YES)
                            else -> {}
                          }
                        }
                      },
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      text = themeLabel(theme),
                      color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                              else MaterialTheme.colorScheme.onSurfaceVariant,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium
                    )
                  }
                }
              }
            }

            // AI Chat Naming Toggle
            val isFarsi = context.resources.configuration.locales[0].language == "fa"
            Column(modifier = Modifier.fillMaxWidth()) {
              Text(
                if (isFarsi) "انتخاب نام چت توسط هوش مصنوعی" else "AI Chat Naming",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                modifier = Modifier.padding(bottom = 8.dp)
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                listOf(true, false).forEach { enabledValue ->
                  val isSelected = ThemeSettings.aiChatNamingEnabled.value == enabledValue
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .height(44.dp)
                      .clip(CircleShape)
                      .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                      )
                      .border(
                        if (isSelected) BorderStroke(1.5.dp, getCartoonOutlineColor())
                        else BorderStroke(0.dp, Color.Transparent),
                        CircleShape
                      )
                      .clickable {
                        ThemeSettings.aiChatNamingEnabled.value = enabledValue
                        modelManagerViewModel.saveAiChatNamingEnabled(enabledValue)
                      },
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      text = if (enabledValue) (if (isFarsi) "روشن" else "ON") else (if (isFarsi) "خاموش" else "OFF"),
                      color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                              else MaterialTheme.colorScheme.onSurfaceVariant,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium
                    )
                  }
                }
              }
            }

            // Tos
            Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
              Text(
                stringResource(R.string.settings_dialog_tos_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
              )
              OutlinedButton(
                onClick = { showTos = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, getCartoonOutlineColor())
              ) {
                Text(stringResource(R.string.settings_dialog_view_app_terms_of_service), fontWeight = FontWeight.Bold)
              }
            }

            // Rate App
            Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
              Text(
                stringResource(R.string.rate_app_label),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
              )
              OutlinedButton(
                onClick = { showRateApp = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, getCartoonOutlineColor())
              ) {
                Text(stringResource(R.string.rate_app_label), fontWeight = FontWeight.Bold)
              }
            }

            // About Us
            Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
              Text(
                stringResource(R.string.about_us_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
              )
              OutlinedButton(
                onClick = onAboutUsClicked,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, getCartoonOutlineColor())
              ) {
                Text(stringResource(R.string.about_us_title), fontWeight = FontWeight.Bold)
              }
            }
          }

          // Button row.
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            // Close button
            Button(
              onClick = { onDismissed() },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.5.dp, getCartoonOutlineColor())
            ) { 
              Text(stringResource(R.string.close), fontWeight = FontWeight.Black) 
            }
          }
        }
      }
    }
  }

  if (showTos) {
    AppTosDialog(onTosAccepted = { showTos = false }, viewingMode = true)
  }


  if (showRateApp) {
    RatingDialog(
      showOptions = false,
      onRate = { showRateApp = false },
      onMaybeLater = {},
      onDontShowAgain = {},
      onDismiss = { showRateApp = false }
    )
  }
}

@Composable
private fun themeLabel(theme: Theme): String {
  return when (theme) {
    Theme.THEME_AUTO -> stringResource(R.string.theme_auto)
    Theme.THEME_LIGHT -> stringResource(R.string.theme_light)
    Theme.THEME_DARK -> stringResource(R.string.theme_dark)
    else -> "Unknown"
  }
}
