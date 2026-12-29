package com.simorgh.ui.benchmark

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BenchmarkModelPicker(
  selectedModelName: String,
  modelNames: List<String>,
  @StringRes titleResId: Int,
  onSelected: (String) -> Unit,
) {
  val scope = rememberCoroutineScope()
  var showBottomSheet by remember { mutableStateOf(false) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  // Bumped on open, dismiss and each selection so a delayed hide from a
  // superseded selection (or a sheet dismissed and reopened meanwhile)
  // cannot close the current sheet.
  var sheetGeneration by remember { mutableIntStateOf(0) }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier =
      Modifier.clip(RoundedCornerShape(12.dp))
        .clickable {
          sheetGeneration++
          showBottomSheet = true
        }
        .background(MaterialTheme.colorScheme.secondaryContainer)
        .border(1.2.dp, getCartoonOutlineColor(), RoundedCornerShape(12.dp))
        .padding(4.dp)
        .padding(start = 8.dp),
  ) {
    Text(
      selectedModelName,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
      overflow = TextOverflow.MiddleEllipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    Icon(
      Icons.Rounded.ArrowDropDown,
      modifier = Modifier.size(20.dp).sizeIn(minWidth = 20.dp),
      contentDescription = null,
    )
  }

  // Model picker.
  if (showBottomSheet) {
    ModalBottomSheet(
      onDismissRequest = {
        sheetGeneration++
        showBottomSheet = false
      },
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(
          stringResource(titleResId),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Black,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(16.dp),
        )
        LazyColumn {
          items(modelNames) { modelName ->
            Row(
              modifier =
                Modifier.clickable {
                    onSelected(modelName)
                    val generation = ++sheetGeneration
                    scope.launch {
                      delay(200)
                      if (generation == sheetGeneration) {
                        sheetState.hide()
                        showBottomSheet = false
                      }
                    }
                  }
                  .padding(horizontal = 16.dp, vertical = 8.dp)
                  .fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.alpha(if (modelName == selectedModelName) 1f else 0f),
              )
              Text(
                modelName,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (modelName == selectedModelName) FontWeight.ExtraBold else FontWeight.Medium
              )
            }
          }
        }
      }
    }
  }
}
