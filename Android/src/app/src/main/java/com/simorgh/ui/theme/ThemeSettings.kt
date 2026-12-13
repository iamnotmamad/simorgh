package com.simorgh.ui.theme

import androidx.compose.runtime.mutableStateOf
import com.simorgh.proto.Theme

object ThemeSettings {
  val themeOverride = mutableStateOf<Theme>(Theme.THEME_AUTO)
  var aiChatNamingEnabled = mutableStateOf(true)
}

