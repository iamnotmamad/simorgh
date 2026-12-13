@file:OptIn(ExperimentalMaterial3Api::class)

package com.simorgh

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simorgh.data.AppBarAction
import com.simorgh.data.AppBarActionType

/** The top app bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimorghTopAppBar(
  title: String,
  modifier: Modifier = Modifier,
  leftAction: AppBarAction? = null,
  rightAction: AppBarAction? = null,
  scrollBehavior: TopAppBarScrollBehavior? = null,
  subtitle: String = "",
) {
  val titleColor = MaterialTheme.colorScheme.onSurface
  CenterAlignedTopAppBar(
    colors =
      TopAppBarDefaults.centerAlignedTopAppBarColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        titleContentColor = titleColor,
      ),
    title = {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (title == stringResource(R.string.app_name)) {
            Icon(
              painterResource(R.drawable.con_alpha),
              modifier = Modifier.size(50.dp),
              contentDescription = null,
              tint = Color.Unspecified,
            )
          }
          BasicText(
            text = title,
            maxLines = 1,
            color = { titleColor },
            style = MaterialTheme.typography.titleMedium,
            autoSize =
              TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 16.sp, stepSize = 1.sp),
          )
        }
        if (subtitle.isNotEmpty()) {
          Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
      }
    },
    modifier = modifier,
    scrollBehavior = scrollBehavior,
    // The button at the left.
    navigationIcon = {
      when (leftAction?.actionType) {
        AppBarActionType.NAVIGATE_UP -> {
          IconButton(onClick = leftAction.actionFn) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.cd_navigate_back_icon),
            )
          }
        }
        AppBarActionType.MENU -> {
          IconButton(onClick = leftAction.actionFn) {
            Icon(
              imageVector = Icons.Rounded.Menu,
              contentDescription = stringResource(R.string.cd_menu),
            )
          }
        }

        else -> {}
      }
    },
    // The "action" component at the right.
    actions = {
      when (rightAction?.actionType) {
        // Click an icon to open "app setting".
        AppBarActionType.APP_SETTING -> {
          IconButton(onClick = rightAction.actionFn) {
            Icon(
              imageVector = Icons.Rounded.Settings,
              contentDescription = stringResource(R.string.cd_app_settings_icon),
              tint = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        // Click a button to navigate up.
        AppBarActionType.NAVIGATE_UP -> {
          TextButton(onClick = rightAction.actionFn) { Text(stringResource(R.string.done)) }
        }

        else -> {}
      }
    },
  )
}

