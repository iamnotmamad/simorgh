package com.simorgh.ui.common

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.simorgh.R
import com.simorgh.data.Model
import kotlin.math.abs
import kotlin.math.ceil

private const val TAG = "AGMemoryWarning"
private const val BYTES_IN_GB = 1024f * 1024 * 1024


/** Composable function to display a memory warning alert dialog. */
@Composable
fun MemoryWarningAlert(onProceeded: () -> Unit, onDismissed: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismissed,
    modifier = Modifier.padding(16.dp),
    shape = RoundedCornerShape(28.dp),
    containerColor = MaterialTheme.colorScheme.surface,
    title = {
      Text(
        stringResource(R.string.memory_warning_title),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
    },
    text = {
      Text(
        stringResource(R.string.memory_warning_content),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
    },
    confirmButton = {
      Button(
        onClick = onProceeded,
        shape = CircleShape,
        border = BorderStroke(1.5.dp, getCartoonOutlineColor())
      ) {
        Text(stringResource(R.string.memory_warning_proceed_anyway))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismissed) {
        Text(stringResource(R.string.cancel))
      }
    },
  )
}

/**
 * Marketed RAM tier of the device in GB (4, 6, 8, 12, ...).
 *
 * MemoryInfo.totalMem excludes kernel/GPU carve-outs, so an 8 GB phone
 * reports roughly 7.3-7.6 GiB and a 6 GB phone about 5.5 GiB. Comparing
 * that raw value against minDeviceMemoryInGb (a marketed tier from the
 * allowlist) flagged every model whose requirement equals the device's
 * tier as low-memory and filtered it out of onboarding/home suggestions.
 * advertisedMem (API 34+) is closer but can still be a decimal-GB value,
 * so normalize both up to the next whole tier, with a small tolerance for
 * devices that report slightly above the tier.
 */
fun deviceMemoryInGb(memoryInfo: ActivityManager.MemoryInfo): Float {
  var rawBytes = memoryInfo.totalMem
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    rawBytes = maxOf(rawBytes, memoryInfo.advertisedMem)
  }
  return deviceMemoryInGb(rawBytes)
}

internal fun deviceMemoryInGb(rawBytes: Long): Float {
  val rawGb = rawBytes / BYTES_IN_GB
  return ceil(rawGb - 0.1f).coerceAtLeast(rawGb)
}

/** Checks if the device's memory is lower than the required minimum for the given model. */
fun isMemoryLow(context: Context, model: Model): Boolean {
  val activityManager =
    context.getSystemService(android.app.Activity.ACTIVITY_SERVICE) as? ActivityManager
  
  if (activityManager == null) return false

  val memoryInfo = ActivityManager.MemoryInfo()
  activityManager.getMemoryInfo(memoryInfo)

  // 1. Check Total/Advertised RAM
  val minDeviceMemoryInGb = model.minDeviceMemoryInGb
  if (minDeviceMemoryInGb != null) {
    val deviceMemInGb = deviceMemoryInGb(memoryInfo)
    Log.d(TAG, "Total/Advertised RAM (GB): $deviceMemInGb, Required: $minDeviceMemoryInGb")
    if (deviceMemInGb < minDeviceMemoryInGb) return true
  }

  // 2. Check FREE RAM
  val requiredFreeRamInGb = model.requiredFreeRamInGb
  if (requiredFreeRamInGb != null) {
    val freeMemInGb = memoryInfo.availMem / BYTES_IN_GB
    Log.d(TAG, "Free RAM (GB): $freeMemInGb, Required Free: $requiredFreeRamInGb")
    if (freeMemInGb < requiredFreeRamInGb) return true
  }

  return false
}

/** Checks if the model's memory requirement exactly matches the device's total or free RAM. */
fun isBestMemoryFit(context: Context, model: Model): Boolean {
  val activityManager =
    context.getSystemService(android.app.Activity.ACTIVITY_SERVICE) as? ActivityManager
  if (activityManager == null) return false

  val memoryInfo = ActivityManager.MemoryInfo()
  activityManager.getMemoryInfo(memoryInfo)

  val minDeviceMemoryInGb = model.minDeviceMemoryInGb
  if (minDeviceMemoryInGb != null) {
    val deviceMemInGb = deviceMemoryInGb(memoryInfo).toInt()
    if (deviceMemInGb == minDeviceMemoryInGb) return true
  }

  val requiredFreeRamInGb = model.requiredFreeRamInGb
  if (requiredFreeRamInGb != null) {
    val freeMemInGb = memoryInfo.availMem / BYTES_IN_GB
    // Use a small epsilon for float comparison
    if (abs(freeMemInGb - requiredFreeRamInGb) < 0.1f) return true
  }

  return false
}


