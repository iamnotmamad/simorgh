package com.simorgh.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.simorgh.data.Task
import com.simorgh.ui.theme.customColors

@Composable
fun getTaskBgColor(task: Task): Color {
  val colorIndex: Int = taskColorIndex(task.index, MaterialTheme.customColors.taskBgColors.size)
  return MaterialTheme.customColors.taskBgColors[colorIndex]
}

@Composable
fun getTaskBgGradientColors(task: Task): List<Color> {
  val colorIndex: Int = taskColorIndex(task.index, MaterialTheme.customColors.taskBgColors.size)
  return MaterialTheme.customColors.taskBgGradientColors[colorIndex]
}

@Composable
fun getTaskIconColor(task: Task): Color {
  val colorIndex: Int = taskColorIndex(task.index, MaterialTheme.customColors.taskIconColors.size)
  return MaterialTheme.customColors.taskIconColors[colorIndex]
}

@Composable
fun getTaskIconColor(index: Int): Color {
  val colorIndex: Int = taskColorIndex(index, MaterialTheme.customColors.taskIconColors.size)
  return MaterialTheme.customColors.taskIconColors[colorIndex]
}

internal fun taskColorIndex(index: Int, colorCount: Int): Int {
  return index.coerceAtLeast(0) % colorCount
}


