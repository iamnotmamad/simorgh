package com.simorgh.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simorgh.R
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Task
import com.simorgh.ui.modelmanager.ModelManagerViewModel

private val SimorghOrange = Color(0xFFFF6D00)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
  modelManagerViewModel: ModelManagerViewModel,
  navigateToTask: (Task) -> Unit,
  navigateUp: () -> Unit
) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  
  BackHandler { navigateUp() }

  Scaffold(
    topBar = {
      CenterAlignedTopAppBar(
        title = {
          Text(if (isRtl) "مینی اپ‌ها" else "Mini Apps", fontWeight = FontWeight.Black)
        },
        navigationIcon = {
          IconButton(onClick = navigateUp) {
            Icon(if (isRtl) Icons.Rounded.ArrowForward else Icons.Rounded.ArrowBack, null)
          }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
      )
    },
    containerColor = MaterialTheme.colorScheme.background
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        ToolCardSquare(
          title = if (isRtl) "آزمایشگاه دستور" else "Prompt Lab",
          subtitle = if (isRtl) "مدل‌های زبانی" else "Language Models",
          icon = Icons.Rounded.Science,
          modifier = Modifier.weight(1f),
          onClick = {
            val task = modelManagerViewModel.getTaskById(BuiltInTaskId.LLM_PROMPT_LAB)
            if (task != null) navigateToTask(task)
          }
        )

        ToolCardSquare(
          title = if (isRtl) "ترجمه" else "Translation",
          subtitle = if (isRtl) "ترجمه هوشمند" else "Smart Translate",
          icon = Icons.Rounded.Translate,
          modifier = Modifier.weight(1f),
          onClick = {
            val task = modelManagerViewModel.getTaskById(BuiltInTaskId.LLM_TRANSLATE)
            if (task != null) navigateToTask(task)
          }
        )
      }
    }
  }
}

@Composable
private fun ToolCardSquare(
  title: String,
  subtitle: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Card(
    modifier = modifier
      .aspectRatio(1f)
      .shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    border = BorderStroke(1.5.dp, getCartoonOutlineColor())
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(56.dp)
          .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
          .border(2.dp, getCartoonOutlineColor(), CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
      }
      
      Spacer(modifier = Modifier.height(12.dp))
      
      Text(
        title, 
        style = MaterialTheme.typography.titleMedium, 
        fontWeight = FontWeight.Black,
        textAlign = TextAlign.Center,
        maxLines = 1
      )
      
      Text(
        subtitle, 
        style = MaterialTheme.typography.labelSmall, 
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.padding(top = 4.dp)
      )
    }
  }
}

@Composable
private fun ToolCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  onClick: () -> Unit
) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .height(140.dp)
      .shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black)
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    border = BorderStroke(1.5.dp, getCartoonOutlineColor())
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(20.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
          .border(2.dp, getCartoonOutlineColor(), CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
      }
      
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          subtitle, 
          style = MaterialTheme.typography.bodyMedium, 
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2
        )
      }
      
      Icon(
        if (LocalLayoutDirection.current == LayoutDirection.Rtl) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, 
        null,
        tint = SimorghOrange
      )
    }
  }
}
