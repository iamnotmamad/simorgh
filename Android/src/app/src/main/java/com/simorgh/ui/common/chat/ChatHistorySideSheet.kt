package com.simorgh.ui.common.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.simorgh.ui.theme.customColors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.simorgh.ui.common.getCartoonOutlineColor
import com.simorgh.ui.theme.SimorghOrange
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simorgh.R


@Composable
fun ChatHistorySideSheetContent(
  history: List<com.simorgh.proto.ChatSessionProto>,
  onHistoryItemClicked: (String) -> Unit,
  onHistoryItemDeleted: (String) -> Unit,
  onHistoryItemRenamed: (String, String) -> Unit = { _, _ -> },
  onHistoryItemsDeleteAll: () -> Unit,
  onNewChatClicked: () -> Unit,
  onDismissed: () -> Unit,
) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
  var showConfirmDeleteDialog by remember { mutableStateOf(false) }
  var showConfirmBulkDeleteDialog by remember { mutableStateOf(false) }
  var itemToDelete by remember { mutableStateOf<String?>(null) }
  var chatNameToEdit by remember { mutableStateOf("") }
  var editingSessionId by remember { mutableStateOf<String?>(null) }
  var searchQuery by remember { mutableStateOf("") }

  // Bulk selection states
  var selectedSessionIds by remember { mutableStateOf(setOf<String>()) }
  var isBulkMode by remember { mutableStateOf(false) }

  androidx.compose.runtime.LaunchedEffect(Unit) {
    kotlinx.coroutines.delay(50)
    focusManager.clearFocus(force = true)
  }

  val filteredHistory = remember(history, searchQuery) {
    // Trim like the featured-skills and logs searches do: keyboards append a
    // trailing space after a completed word (and pasted queries carry one),
    // and the untrimmed query then matched nothing when that word ended the
    // title, so the history looked empty even though the chat was there.
    val query = searchQuery.trim()
    if (query.isEmpty()) history
    else history.filter { it.title.contains(query, ignoreCase = true) }
  }

  val groupedHistory = remember(filteredHistory) {
      // Group by calendar day, not by rolling 24h windows: a chat from
      // yesterday 23:59 viewed today 00:01 was labelled "Today", and one
      // from two calendar days ago but under 48h old was labelled
      // "Yesterday". Start-of-day arithmetic also handles DST days, whose
      // length is not 24h.
      val startOfToday =
          java.util.Calendar.getInstance().apply {
              set(java.util.Calendar.HOUR_OF_DAY, 0)
              set(java.util.Calendar.MINUTE, 0)
              set(java.util.Calendar.SECOND, 0)
              set(java.util.Calendar.MILLISECOND, 0)
          }
      val startOfYesterday = (startOfToday.clone() as java.util.Calendar).apply {
          add(java.util.Calendar.DAY_OF_MONTH, -1)
      }
      val startOfWeek = (startOfToday.clone() as java.util.Calendar).apply {
          add(java.util.Calendar.DAY_OF_MONTH, -6)
      }
      filteredHistory.groupBy { session ->
          when {
              session.timestampMs >= startOfToday.timeInMillis ->
                  if(isRtl) "امروز" else "Today"
              session.timestampMs >= startOfYesterday.timeInMillis ->
                  if(isRtl) "دیروز" else "Yesterday"
              session.timestampMs >= startOfWeek.timeInMillis ->
                  if(isRtl) "۷ روز اخیر" else "Last 7 Days"
              else -> if(isRtl) "قدیمی‌تر" else "Older"
          }
      }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .fillMaxSize()
      .padding(horizontal = 12.dp, vertical = 24.dp)
  ) {
    // Top Row: Centered title with icons properly distributed in a Row to prevent overlapping
    Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isRtl) {
        IconButton(
          onClick = onDismissed,
          modifier = Modifier.size(32.dp)
        ) {
          Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close_icon), modifier = Modifier.size(18.dp))
        }
      } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onNewChatClicked,
            modifier = Modifier.size(32.dp)
          ) {
            Icon(
                Icons.Rounded.AddComment, 
                contentDescription = stringResource(R.string.new_chat),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
          }
          IconButton(
            onClick = {
              if (isBulkMode) {
                if (selectedSessionIds.isNotEmpty()) {
                  // Bulk deletion is irreversible and there was no way to leave
                  // bulk mode without deleting the selection; a single stray tap
                  // on the trash icon wiped every selected chat. Ask first, like
                  // single-item and delete-all already do.
                  showConfirmBulkDeleteDialog = true
                } else {
                  isBulkMode = false
                }
              } else {
                isBulkMode = true
              }
            },
            modifier = Modifier.size(32.dp)
          ) {
            Icon(
              if (isBulkMode) Icons.Rounded.Delete else Icons.Rounded.Check,
              contentDescription = "Bulk Mode",
              modifier = Modifier.size(18.dp),
              tint = if (isBulkMode && selectedSessionIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
          }
        }
      }

      Text(
        stringResource(R.string.chat_history_title),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      if (isRtl) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onNewChatClicked,
            modifier = Modifier.size(32.dp)
          ) {
            Icon(
                Icons.Rounded.AddComment, 
                contentDescription = stringResource(R.string.new_chat),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
          }
          IconButton(
            onClick = {
              if (isBulkMode) {
                if (selectedSessionIds.isNotEmpty()) {
                  // Bulk deletion is irreversible and there was no way to leave
                  // bulk mode without deleting the selection; a single stray tap
                  // on the trash icon wiped every selected chat. Ask first, like
                  // single-item and delete-all already do.
                  showConfirmBulkDeleteDialog = true
                } else {
                  isBulkMode = false
                }
              } else {
                isBulkMode = true
              }
            },
            modifier = Modifier.size(32.dp)
          ) {
            Icon(
              if (isBulkMode) Icons.Rounded.Delete else Icons.Rounded.Check,
              contentDescription = "Bulk Mode",
              modifier = Modifier.size(18.dp),
              tint = if (isBulkMode && selectedSessionIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
          }
        }
      } else {
        IconButton(
          onClick = onDismissed,
          modifier = Modifier.size(32.dp)
        ) {
          Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close_icon), modifier = Modifier.size(18.dp))
        }
      }
    }

    // Search Bar
    OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        placeholder = { Text(if(isRtl) "جستجو..." else "Search...", style = MaterialTheme.typography.bodySmall) },
        leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp)) },
        shape = RoundedCornerShape(12.dp),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SimorghOrange,
            unfocusedBorderColor = getCartoonOutlineColor().copy(alpha = 0.3f)
        )
    )

    Spacer(modifier = Modifier.height(4.dp))
    HorizontalDivider(color = getCartoonOutlineColor().copy(alpha = 0.1f))
    Spacer(modifier = Modifier.height(8.dp))

    // History list
    if (filteredHistory.isEmpty()) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
          stringResource(R.string.logs_viewer_no_matching_logs),
          style = MaterialTheme.typography.bodyMedium,
          color = Color.Gray,
          textAlign = TextAlign.Center
        )
      }
    } else {
      LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groupedHistory.forEach { (groupTitle, sessions) ->
          item {
            Text(
              text = groupTitle,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = SimorghOrange,
              modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
            )
          }
          items(sessions) { session ->
            val isEditing = editingSessionId == session.sessionId
            val isSelected = selectedSessionIds.contains(session.sessionId)
            
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                  if (isSelected) SimorghOrange.copy(alpha = 0.2f)
                  else MaterialTheme.customColors.agentBubbleBgColor.copy(alpha = 0.6f)
                )
                .border(
                  BorderStroke(
                    1.dp,
                    if (isSelected) SimorghOrange else getCartoonOutlineColor().copy(alpha = 0.4f)
                  ),
                  RoundedCornerShape(12.dp)
                )
                .clickable {
                  if (isBulkMode) {
                    selectedSessionIds = if (isSelected) selectedSessionIds - session.sessionId else selectedSessionIds + session.sessionId
                  } else {
                    if (!isEditing) onHistoryItemClicked(session.sessionId)
                  }
                }
                .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  if (isEditing) {
                    OutlinedTextField(
                      value = chatNameToEdit,
                      onValueChange = { chatNameToEdit = it },
                      modifier = Modifier.fillMaxWidth(),
                      shape = RoundedCornerShape(8.dp),
                      singleLine = true,
                      textStyle = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                      colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SimorghOrange,
                        unfocusedBorderColor = getCartoonOutlineColor()
                      )
                    )
                  } else {
                    Text(
                      session.title,
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                if (isEditing) {
                  IconButton(
                    onClick = {
                      onHistoryItemRenamed(session.sessionId, chatNameToEdit)
                      editingSessionId = null
                    },
                    modifier = Modifier.size(24.dp)
                  ) {
                    Icon(
                      Icons.Rounded.Check,
                      contentDescription = "Save",
                      tint = SimorghOrange,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                } else if (!isBulkMode) {
                  // Actions menu
                  var showMenu by remember { mutableStateOf(false) }
                  Box {
                    IconButton(
                      onClick = { showMenu = true },
                      modifier = Modifier.size(24.dp),
                    ) {
                      Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp),
                      )
                    }
                    DropdownMenu(
                      expanded = showMenu,
                      onDismissRequest = { showMenu = false },
                      shape = RoundedCornerShape(12.dp),
                      containerColor = MaterialTheme.colorScheme.surface,
                      border = BorderStroke(1.dp, getCartoonOutlineColor().copy(alpha = 0.1f)),
                    ) {
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit), style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp)) },
                        onClick = {
                          showMenu = false
                          editingSessionId = session.sessionId
                          chatNameToEdit = session.title
                        }
                      )
                      DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                          showMenu = false
                          itemToDelete = session.sessionId
                        }
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showConfirmDeleteDialog) {
      AlertDialog(
        onDismissRequest = { showConfirmDeleteDialog = false },
        shape = RoundedCornerShape(28.dp),
        title = { Text(stringResource(R.string.clear_history_dialog_title), fontWeight = FontWeight.Black) },
        text = { Text(stringResource(R.string.clear_history_dialog_content)) },
        confirmButton = {
          Button(
            onClick = {
              showConfirmDeleteDialog = false
              onHistoryItemsDeleteAll()
            },
            shape = CircleShape,
            border = BorderStroke(1.dp, getCartoonOutlineColor())
          ) {
            Text(stringResource(R.string.ok), fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showConfirmDeleteDialog = false }) {
            Text(stringResource(R.string.cancel))
          }
        },
      )
    }

    if (showConfirmBulkDeleteDialog) {
      AlertDialog(
        onDismissRequest = { showConfirmBulkDeleteDialog = false },
        shape = RoundedCornerShape(28.dp),
        title = { Text(stringResource(R.string.clear_history_dialog_title), fontWeight = FontWeight.Black) },
        text = { Text(stringResource(R.string.clear_history_dialog_content)) },
        confirmButton = {
          Button(
            onClick = {
              showConfirmBulkDeleteDialog = false
              selectedSessionIds.forEach { onHistoryItemDeleted(it) }
              selectedSessionIds = emptySet()
              isBulkMode = false
            },
            shape = CircleShape,
            border = BorderStroke(1.dp, getCartoonOutlineColor())
          ) {
            Text(stringResource(R.string.ok), fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showConfirmBulkDeleteDialog = false }) {
            Text(stringResource(R.string.cancel))
          }
        },
      )
    }

    if (itemToDelete != null) {
      AlertDialog(
        onDismissRequest = { itemToDelete = null },
        shape = RoundedCornerShape(28.dp),
        title = { Text(stringResource(R.string.delete), fontWeight = FontWeight.Black) },
        text = { Text(stringResource(R.string.clear_history_dialog_content)) },
        confirmButton = {
          Button(
            onClick = {
              val toDel = itemToDelete
              itemToDelete = null
              if (toDel != null) {
                onHistoryItemDeleted(toDel)
              }
            },
            shape = CircleShape,
            border = BorderStroke(1.dp, getCartoonOutlineColor())
          ) {
            Text(stringResource(R.string.ok), fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { itemToDelete = null }) { Text(stringResource(R.string.cancel)) }
        },
      )
    }
  }
}
