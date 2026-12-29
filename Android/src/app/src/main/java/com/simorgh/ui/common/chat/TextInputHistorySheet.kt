package com.simorgh.ui.common.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.ui.theme.customColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextInputHistorySheet(
  history: List<String>,
  onHistoryItemClicked: (String) -> Unit,
  onHistoryItemDeleted: (String) -> Unit,
  onHistoryItemsDeleteAll: () -> Unit,
  onDismissed: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState()
  val scope = rememberCoroutineScope()

  ModalBottomSheet(
    onDismissRequest = onDismissed,
    sheetState = sheetState,
    modifier = Modifier.wrapContentHeight(),
  ) {
    SheetContent(
      history = history,
      onHistoryItemClicked = { item ->
        scope.launch {
          sheetState.hide()
          delay(100)
          onHistoryItemClicked(item)
          onDismissed()
        }
      },
      onHistoryItemDeleted = onHistoryItemDeleted,
      onHistoryItemsDeleteAll = {
        scope.launch {
          sheetState.hide()
          onDismissed()
          onHistoryItemsDeleteAll()
        }
      },
      onDismissed = {
        scope.launch {
          sheetState.hide()
          onDismissed()
        }
      },
    )
  }
}

@Composable
private fun SheetContent(
  history: List<String>,
  onHistoryItemClicked: (String) -> Unit,
  onHistoryItemDeleted: (String) -> Unit,
  onHistoryItemsDeleteAll: () -> Unit,
  onDismissed: () -> Unit,
) {
  var showConfirmDeleteDialog by remember { mutableStateOf(false) }

  Column {
    Box(contentAlignment = Alignment.CenterEnd) {
      Text(
        stringResource(R.string.text_input_history),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        textAlign = TextAlign.Center,
      )
      IconButton(
        modifier = Modifier.padding(end = 12.dp),
        onClick = { showConfirmDeleteDialog = true },
      ) {
        Icon(
          Icons.Rounded.DeleteSweep,
          contentDescription = stringResource(R.string.cd_clear_input_history_icon),
        )
      }
    }
    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(history, key = { it }) { item ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp)
              .clip(RoundedCornerShape(24.dp))
              .background(MaterialTheme.customColors.agentBubbleBgColor.copy(alpha = 0.5f))
              .border(1.5.dp, getCartoonOutlineColor(), RoundedCornerShape(24.dp))
              .clickable { onHistoryItemClicked(item) },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            item,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 16.dp).padding(start = 16.dp).weight(1f),
          )
          IconButton(
            modifier = Modifier.padding(end = 8.dp),
            // Delete immediately: deferring inside this composition's scope
            // meant dismissing the sheet within the delay cancelled the
            // scope and the entry silently survived.
            onClick = { onHistoryItemDeleted(item) },
          ) {
            Icon(
              Icons.Rounded.Delete,
              contentDescription = stringResource(R.string.cd_delete_input_history_entry_icon),
            )
          }
        }
      }
    }
  }

  if (showConfirmDeleteDialog) {
    AlertDialog(
      onDismissRequest = { showConfirmDeleteDialog = false },
      title = { Text(stringResource(R.string.clear_history_dialog_title)) },
      text = { Text(stringResource(R.string.clear_history_dialog_content)) },
      confirmButton = {
        Button(
          onClick = {
            showConfirmDeleteDialog = false
            onHistoryItemsDeleteAll()
          },
          border = BorderStroke(1.dp, getCartoonOutlineColor()),
          shape = RoundedCornerShape(24.dp)
        ) {
          Text(stringResource(R.string.ok))
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmDeleteDialog = false }) {
          Text(stringResource(R.string.cancel))
        }
      },
    )
  }
}
