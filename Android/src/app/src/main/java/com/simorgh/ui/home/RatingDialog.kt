package com.simorgh.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.simorgh.R
import com.simorgh.ui.common.getCartoonOutlineColor
import kotlinx.coroutines.delay

private const val ANIMATION_DURATION = 6000
private val SimorghOrange = Color(0xFFFF6D00)

@Composable
fun RatingDialog(
    showOptions: Boolean = false,
    onRate: () -> Unit,
    onMaybeLater: () -> Unit = {},
    onDontShowAgain: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var showPublicStorePicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Box {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(R.string.rate_dialog_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                    )

                    Text(
                        stringResource(R.string.rate_dialog_message),
                        style = MaterialTheme.typography.bodyMedium
                    )

                    // 5 animated stars (Decorative)
                    AnimatedStars(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )

                    Button(
                        onClick = {
                            val store = try { com.simorgh.BuildConfig.RATING_STORE } catch (_: Exception) { "public" }
                            if (store == "public") {
                                showPublicStorePicker = true
                            } else {
                                onRate()
                                openMarket(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange)
                    ) {
                        Text(
                            stringResource(R.string.rate_app_label),
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }

                    if (showOptions) {
                        OutlinedButton(
                            onClick = onDontShowAgain,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, SimorghOrange),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SimorghOrange)
                        ) {
                            Text(stringResource(R.string.dont_show_again_label), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Red X close button at top corner
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(if (isRtl) Alignment.TopStart else Alignment.TopEnd)
                        .padding(8.dp)
                        .size(32.dp),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = Color.Red,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }

    if (showPublicStorePicker) {
        StorePickerDialog(
            onDismiss = { showPublicStorePicker = false },
            onSelectStore = { storeType ->
                showPublicStorePicker = false
                onRate()
                openSpecificStore(context, storeType)
            }
        )
    }
}

@Composable
fun StorePickerDialog(onDismiss: () -> Unit, onSelectStore: (String) -> Unit) {
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isRtl) "انتخاب فروشگاه" else "Select Store", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onSelectStore("bazar") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange)
                ) {
                    Text(if (isRtl) "کافه بازار" else "Cafe Bazaar", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onSelectStore("myket") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange)
                ) {
                    Text(if (isRtl) "مایکت" else "Myket", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onSelectStore("play") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange)
                ) {
                    Text(if (isRtl) "گوگل پلی" else "Google Play", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "انصراف" else "Cancel")
            }
        }
    )
}

@Composable
private fun AnimatedStars(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "stars")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = ANIMATION_DURATION, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "starProgress"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(5) { index ->
            val fillProgress = ((progress - (index / 5f)) / 0.2f).coerceIn(0f, 1f)

            StarIcon(
                fillProgress = fillProgress,
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer {
                        scaleX = 0.9f + 0.1f * fillProgress
                        scaleY = 0.9f + 0.1f * fillProgress
                    }
            )
        }
    }
}

@Composable
private fun StarIcon(fillProgress: Float, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Hollow star (background)
        Text(
            "\u2606",
            fontSize = 36.sp,
            color = Color.Gray.copy(alpha = 0.3f),
            modifier = Modifier.graphicsLayer { alpha = 1f - fillProgress }
        )
        // Filled star (overlay)
        Text(
            "\u2605",
            fontSize = 36.sp,
            color = SimorghOrange,
            modifier = Modifier.graphicsLayer { alpha = fillProgress }
        )
    }
}

@Composable
fun AutoRatingPrompt(context: Context) {
    val prefs = remember { context.getSharedPreferences("simorgh_rating_prefs", Context.MODE_PRIVATE) }
    var showRatingDialog by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        val neverShow = prefs.getBoolean("never_show_rating", false)
        if (neverShow) return@LaunchedEffect

        var lastPromptTime = prefs.getLong("last_rating_prompt_time", 0L)
        var activeMillis = prefs.getLong("active_usage_millis", 0L)

        val dayMillis = 24 * 60 * 60 * 1000L
        val tenMinutesMillis = 10 * 60 * 1000L

        // Tick every 30 s, not every second: the old loop wrote
        // SharedPreferences once per second for as long as the app stayed
        // open -- including the whole day-long cooldown after the usage
        // threshold was already met, when nothing could change. That is
        // constant disk churn and battery drain for a rating prompt.
        // Losing up to one tick of usage time if the process dies is fine.
        val tickMillis = 30_000L
        while (true) {
            if (prefs.getBoolean("never_show_rating", false)) break

            val now = System.currentTimeMillis()
            // A lastPromptTime in the future (clock moved backwards) made
            // timeSinceLastPrompt negative and suppressed the prompt until
            // the clock caught up; treat it as cooldown already elapsed.
            val cooldownElapsed =
                lastPromptTime == 0L || now < lastPromptTime || now - lastPromptTime >= dayMillis
            if (
                activeMillis >= tenMinutesMillis &&
                    cooldownElapsed &&
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) {
                showRatingDialog = true
                // Do not break: this composable sits at the app root and is
                // never recreated, so breaking meant "maybe later" was never
                // asked again for the whole process lifetime, however long
                // the app stayed open. Wait for the dialog to be answered,
                // then re-read what its callbacks persisted and keep going.
                while (showRatingDialog) {
                    delay(1000)
                }
                if (prefs.getBoolean("never_show_rating", false)) break
                lastPromptTime = prefs.getLong("last_rating_prompt_time", 0L)
                activeMillis = prefs.getLong("active_usage_millis", 0L)
                continue
            }

            val waitMillis =
                if (activeMillis < tenMinutesMillis) {
                    minOf(tickMillis, tenMinutesMillis - activeMillis)
                } else if (cooldownElapsed) {
                    // Threshold and cooldown both met but the app is in the
                    // background; re-check on the normal tick, not every
                    // second, and show the prompt once it is foregrounded.
                    tickMillis
                } else {
                    minOf(tickMillis, (lastPromptTime + dayMillis - now).coerceAtLeast(1000L))
                }
            delay(waitMillis)
            if (prefs.getBoolean("never_show_rating", false)) break

            // Only foreground time is active usage: the composition (and
            // this delay) stays alive while the app is backgrounded, so
            // counting every tick credited hours in the background towards
            // the ten minutes and the prompt fired on return. And once the
            // threshold is met, stop counting/writing while the cooldown
            // runs out instead of churning SharedPreferences every tick.
            if (
                activeMillis < tenMinutesMillis &&
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) {
                activeMillis += waitMillis
                prefs.edit().putLong("active_usage_millis", activeMillis).apply()
            }
        }
    }

    if (showRatingDialog) {
        RatingDialog(
            showOptions = false,
            onRate = {
                prefs.edit().putBoolean("never_show_rating", true).apply()
                showRatingDialog = false
            },
            onMaybeLater = {
                prefs.edit()
                    .putLong("last_rating_prompt_time", System.currentTimeMillis())
                    .putLong("active_usage_millis", 0L)
                    .apply()
                showRatingDialog = false
            },
            onDontShowAgain = {
                prefs.edit().putBoolean("never_show_rating", true).apply()
                showRatingDialog = false
            },
            onDismiss = {
                prefs.edit()
                    .putLong("last_rating_prompt_time", System.currentTimeMillis())
                    .putLong("active_usage_millis", 0L)
                    .apply()
                showRatingDialog = false
            }
        )
    }
}

fun openSpecificStore(context: Context, storeType: String) {
    val packageName = context.packageName
    when (storeType) {
        "bazar" -> {
            val bazarIntent = Intent(Intent.ACTION_VIEW, Uri.parse("bazaar://details?id=$packageName"))
            bazarIntent.setPackage("com.farsitel.bazaar")
            try {
                context.startActivity(bazarIntent)
            } catch (_: Exception) {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cafebazaar.ir/app/$packageName"))
                runCatching { context.startActivity(browserIntent) }
            }
        }
        "myket" -> {
            val myketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("myket://comment?id=$packageName"))
            myketIntent.setPackage("ir.mservices.myket")
            try {
                context.startActivity(myketIntent)
            } catch (_: Exception) {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$packageName"))
                runCatching { context.startActivity(browserIntent) }
            }
        }
        else -> {
            val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
            playIntent.setPackage("com.android.vending")
            try {
                context.startActivity(playIntent)
            } catch (_: Exception) {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
                runCatching { context.startActivity(browserIntent) }
            }
        }
    }
}

fun openMarket(context: Context) {
    val store = try { com.simorgh.BuildConfig.RATING_STORE } catch (_: Exception) { "public" }
    openSpecificStore(context, store)
}
