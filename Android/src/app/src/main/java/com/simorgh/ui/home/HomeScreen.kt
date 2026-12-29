package com.simorgh.ui.home

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.simorgh.ui.common.getCartoonOutlineColor
import com.simorgh.ui.common.deviceMemoryInGb
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.simorgh.R
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.simorgh.ui.common.tos.AppTosDialog
import com.simorgh.ui.common.tos.TosViewModel
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import kotlinx.coroutines.delay

private val SimorghOrange = Color(0xFFFF6D00)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  modelManagerViewModel: ModelManagerViewModel,
  tosViewModel: TosViewModel,
  navigateToTaskScreen: (Task) -> Unit,
  onModelsClicked: () -> Unit,
  onNotificationsClicked: () -> Unit,
  onToolsClicked: () -> Unit,
  onAboutUsClicked: () -> Unit,
  onBenchmarkClicked: (Model?) -> Unit,
  enableAnimation: Boolean,
  modifier: Modifier = Modifier,
  gm4: Boolean = false,
) {
  val uiState by modelManagerViewModel.uiState.collectAsState()
  var showSettingsDialog by remember { mutableStateOf(false) }
  var showTosDialog by remember { mutableStateOf(!tosViewModel.getIsTosAccepted()) }
  val context = LocalContext.current
  val isRtl = context.resources.configuration.layoutDirection == android.util.LayoutDirection.RTL

  if (!showTosDialog) {
    var loadingModelAllowlistDelayed by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.loadingModelAllowlist) {
      if (uiState.loadingModelAllowlist) {
        delay(200)
        if (uiState.loadingModelAllowlist) {
          loadingModelAllowlistDelayed = true
        }
      } else {
        loadingModelAllowlistDelayed = false
      }
    }

    if (loadingModelAllowlistDelayed) {
      LoadingScreen()
    }

    if (!loadingModelAllowlistDelayed && !uiState.loadingModelAllowlist) {
      NotificationPermissionEffect(context)

      Scaffold(
          containerColor = MaterialTheme.colorScheme.background,
          contentWindowInsets = WindowInsets(0, 0, 0, 0)
      ) { innerPadding ->
        CompositionLocalProvider(LocalLayoutDirection provides (if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr)) {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
          ) {
            HomeBackgroundGradient()

            Column(
              modifier =
                Modifier.fillMaxSize().padding(horizontal = 0.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Spacer(modifier = Modifier.statusBarsPadding())

              val onboardingChoices = remember { modelManagerViewModel.dataStoreRepository.getUserOnboardingChoices() }
              val recommendedModelName = remember { modelManagerViewModel.dataStoreRepository.getRecommendedModelName() }
              val isPersonalized = onboardingChoices.isNotEmpty()

              val bestModel = remember(uiState.tasks, recommendedModelName) {
                  if (recommendedModelName != null) {
                      modelManagerViewModel.getModelByName(recommendedModelName)
                  } else {
                      findBestModel(uiState.tasks.flatMap { it.models }, context)
                  }
              }

              NewHeader(
                onSettingsClick = { showSettingsDialog = true },
                onToolsClick = onToolsClicked,
                onHomeClick = { /* Home */ },
                onModelsClick = onModelsClicked,
                onStatusClick = { onBenchmarkClicked(bestModel) },
                isRtl = isRtl,
                modifier = Modifier.padding(top = 16.dp)
              )

              Spacer(modifier = Modifier.weight(1f))

              ResourceMonitorCard(context)

              Spacer(modifier = Modifier.weight(1f))

              ActionCardsRow(
                onMiniAppsClick = onToolsClicked,
                onSeekerClick = {
                  val task = uiState.tasks.find { it.id == BuiltInTaskId.LLM_CHAT } ?: uiState.tasks.find { it.id == BuiltInTaskId.LLM_AGENT_CHAT }
                  if (task != null) {
                    navigateToTaskScreen(task)
                  }
                }
              )

              Spacer(modifier = Modifier.weight(1f))

              QuickRunCard(
                  bestModel = bestModel,
                  isPersonalized = isPersonalized,
                  onModelsClicked = onModelsClicked
              )

              Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
              Spacer(modifier = Modifier.height(16.dp))
            }
          }
        }
      }
    }
  }

  HomeDialogs(
    showTosDialog = showTosDialog,
    showSettingsDialog = showSettingsDialog,
    uiState = uiState,
    tosViewModel = tosViewModel,
    modelManagerViewModel = modelManagerViewModel,
    onTosAccepted = { showTosDialog = false },
    onSettingsDismissed = { showSettingsDialog = false },
    onAboutUsClicked = {
      showSettingsDialog = false
      onAboutUsClicked()
    }
  )
}

@Composable
private fun LoadingScreen() {
  Column(
    modifier = Modifier.fillMaxSize().background(Color(0xFF0E0E0E)),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Image(
      painter = painterResource(R.drawable.ic_app_logo),
      contentDescription = null,
      modifier = Modifier.size(150.dp)
    )
    Spacer(modifier = Modifier.height(48.dp))
    val infiniteTransition = rememberInfiniteTransition(label = "loadingDots")
    Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      repeat(3) { index ->
        val scale by infiniteTransition.animateFloat(
          initialValue = 0.5f,
          targetValue = 1.5f,
          animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = index * 150, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
          ),
          label = "dotScale"
        )
        Box(
          modifier = Modifier
            .size(12.dp)
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
              alpha = (scale + 0.5f) / 2f
            }
            .background(SimorghOrange, CircleShape)
        )
      }
    }
  }
}

@Composable
private fun NotificationPermissionEffect(context: Context) {
  val requestPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }
  LaunchedEffect(Unit) {
    delay(2000)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }
}

@Composable
private fun HomeBackgroundGradient() {
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f), Color.Transparent)
          )
        )
  )
}

@Composable
private fun HomeDialogs(
  showTosDialog: Boolean,
  showSettingsDialog: Boolean,
  uiState: com.simorgh.ui.modelmanager.ModelManagerUiState,
  tosViewModel: TosViewModel,
  modelManagerViewModel: ModelManagerViewModel,
  onTosAccepted: () -> Unit,
  onSettingsDismissed: () -> Unit,
  onAboutUsClicked: () -> Unit,
) {
  if (showTosDialog) {
    AppTosDialog(onTosAccepted = { onTosAccepted(); tosViewModel.acceptTos() })
  }
  if (showSettingsDialog) {
    SettingsDialog(
      curThemeOverride = modelManagerViewModel.readThemeOverride(),
      modelManagerViewModel = modelManagerViewModel,
      onDismissed = onSettingsDismissed,
      onAboutUsClicked = onAboutUsClicked
    )
  }
  if (uiState.loadingModelAllowlistError.isNotEmpty()) {
    AlertDialog(
      icon = { Icon(Icons.Rounded.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
      title = { Text(uiState.loadingModelAllowlistError) },
      text = { Text(stringResource(R.string.error_check_connection)) },
      onDismissRequest = { modelManagerViewModel.loadModelAllowlist() },
      confirmButton = { TextButton(onClick = { modelManagerViewModel.loadModelAllowlist() }) { Text(stringResource(R.string.retry)) } },
      dismissButton = { TextButton(onClick = { modelManagerViewModel.clearLoadModelAllowlistError() }) { Text(stringResource(R.string.cancel)) } },
    )
  }
}

private fun getRamUsage(context: Context): Pair<Float, String> {
  val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
  val memoryInfo = ActivityManager.MemoryInfo()
  activityManager.getMemoryInfo(memoryInfo)
  val total = memoryInfo.totalMem.toFloat()
  val available = memoryInfo.availMem.toFloat()
  val used = total - available
  val gb = 1024 * 1024 * 1024f
  return Pair(if (total > 0) used / total else 0f, String.format("%.1f GB / %.1f GB", used / gb, total / gb))
}

private fun getStorageUsage(): Pair<Float, String> {
  val stat = StatFs(Environment.getDataDirectory().path)
  val total = stat.totalBytes.toFloat()
  val available = stat.availableBytes.toFloat()
  val used = total - available
  val gb = 1024 * 1024 * 1024f
  return Pair(if (total > 0) used / total else 0f, String.format("%.1f GB / %.1f GB", used / gb, total / gb))
}

private fun findBestModel(models: List<Model>, context: Context): Model? {
  val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
  val memoryInfo = ActivityManager.MemoryInfo()
  activityManager.getMemoryInfo(memoryInfo)
  val totalMemGb = deviceMemoryInGb(memoryInfo)
  return models.filter { it.isLlm }.minByOrNull { model ->
    val minMem = model.minDeviceMemoryInGb ?: 0
    if (minMem <= totalMemGb) totalMemGb - minMem else Float.MAX_VALUE
  }
}

@Composable
private fun NewHeader(
  onSettingsClick: () -> Unit,
  onToolsClick: () -> Unit,
  onHomeClick: () -> Unit,
  onModelsClick: () -> Unit,
  onStatusClick: () -> Unit,
  isRtl: Boolean,
  modifier: Modifier = Modifier,
) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Surface(
      modifier = modifier
        .padding(horizontal = 16.dp)
        .shadow(8.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.5.dp, getCartoonOutlineColor())
    ) {
      Row(
        modifier = Modifier.padding(12.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HeaderIconButton(Icons.Rounded.Settings, onSettingsClick, stringResource(R.string.drawer_settings_label), modifier = Modifier.weight(1f))
        HeaderIconButton(Icons.Rounded.Apps, onToolsClick, if (isRtl) "مینی اپ‌ها" else "Mini Apps", modifier = Modifier.weight(1f))
        HeaderIconButton(Icons.Rounded.Home, onHomeClick, stringResource(R.string.home), isSelected = true, modifier = Modifier.weight(1f))
        HeaderIconButton(Icons.Rounded.Dns, onModelsClick, stringResource(R.string.drawer_models_label), modifier = Modifier.weight(1f))
        HeaderIconButton(Icons.Rounded.Analytics, onStatusClick, stringResource(R.string.benchmark), modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun HeaderIconButton(icon: ImageVector, onClick: () -> Unit, label: String, isSelected: Boolean = false, modifier: Modifier = Modifier) {
  Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(
      modifier = Modifier
        .size(54.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(if (isSelected) SimorghOrange.copy(alpha = 0.15f) else Color.Transparent)
        .border(if (isSelected) BorderStroke(2.dp, SimorghOrange) else BorderStroke(0.dp, Color.Transparent), RoundedCornerShape(18.dp))
        .clickable(onClick = onClick),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (isSelected) SimorghOrange else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(28.dp),
      )
    }
    Text(
      text = label, 
      style = MaterialTheme.typography.labelSmall, 
      color = if (isSelected) SimorghOrange else MaterialTheme.colorScheme.onSurface,
      fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
      maxLines = 1,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth()
    )
  }
}

@Composable
private fun ResourceMonitorCard(context: Context) {
  val ramInfo = getRamUsage(context)
  val storageInfo = getStorageUsage()

  Card(
    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
      .shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.5.dp, getCartoonOutlineColor())
  ) {
    Box {
      CartoonParticles(modifier = Modifier.matchParentSize())
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ResourceRow(if (LocalLayoutDirection.current == LayoutDirection.Rtl) "رم (RAM)" else "RAM", ramInfo.first, ramInfo.second, Icons.Rounded.Memory)
        ResourceRow(if (LocalLayoutDirection.current == LayoutDirection.Rtl) "حافظه (Storage)" else "Storage", storageInfo.first, storageInfo.second, Icons.Rounded.SdStorage)
      }
    }
  }
}

@Composable
private fun ResourceRow(label: String, percent: Float, valueText: String, icon: ImageVector) {
  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Box(modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)).border(1.2.dp, getCartoonOutlineColor(), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
              Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
          }
          Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
      }
      Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.2.dp, getCartoonOutlineColor())
      ) {
          Text(valueText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
    Box(modifier = Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).border(1.2.dp, getCartoonOutlineColor(), CircleShape)) {
        Box(modifier = Modifier.fillMaxWidth(percent).fillMaxHeight().background(SimorghOrange, CircleShape).border(1.2.dp, getCartoonOutlineColor(), CircleShape))
    }
  }
}

@Composable
private fun ActionCardsRow(onMiniAppsClick: () -> Unit, onSeekerClick: () -> Unit) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    ActionCard(
      title = if (isRtl) "چت هوشمند" else "Smart Chat",
      subtitle = if (isRtl) "چت | تصویر | صدا" else "Chat | Image | Audio",
      icon = Icons.Rounded.AutoAwesome,
      modifier = Modifier.weight(1f),
      onClick = onSeekerClick
    )
    ActionCard(
      title = if (isRtl) "مینی اپ‌ها" else "Mini Apps",
      subtitle = if (isRtl) "ابزارهای هوش مصنوعی" else "AI Tools",
      icon = Icons.Rounded.Apps,
      modifier = Modifier.weight(1f),
      onClick = onMiniAppsClick
    )
  }
}

@Composable
private fun ActionCard(title: String, subtitle: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
  Card(
    modifier = modifier.aspectRatio(1f).shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black).clickable(onClick = onClick),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    border = BorderStroke(1.5.dp, getCartoonOutlineColor())
  ) {
    Box {
      CartoonParticles(modifier = Modifier.matchParentSize())
      Column(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(modifier = Modifier.size(60.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape).border(2.dp, getCartoonOutlineColor(), CircleShape), contentAlignment = Alignment.Center) {
          Icon(icon, null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 1)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp), lineHeight = 14.sp, maxLines = 2)
      }
    }
  }
}

@Composable
private fun QuickRunCard(
  bestModel: Model?,
  isPersonalized: Boolean,
  onModelsClicked: () -> Unit
) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  Card(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = SimorghOrange),
    border = BorderStroke(2.dp, getCartoonOutlineColor())
  ) {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
      CartoonParticles(modifier = Modifier.matchParentSize(), color = Color.White.copy(alpha = 0.2f))
      
      Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        Surface(color = MaterialTheme.colorScheme.surface, shape = CircleShape, border = BorderStroke(1.5.dp, getCartoonOutlineColor())) {
          Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.onboarding_smart_run), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Black)
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp), tint = SimorghOrange)
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
        
        if (isPersonalized) {
            Text(bestModel?.displayName?.ifEmpty { bestModel.name } ?: "Gemma 4 E2B IT", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
            Text(if (isRtl) "این مدل بهترین کارایی را روی گوشی شما دارد." else "This model has the best performance on your device.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.95f), modifier = Modifier.padding(top = 4.dp))
        } else {
            Text(if (isRtl) "بهترین مدل برای شما چیست؟" else "What is the best model for you?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
            Text(if (isRtl) "برای دریافت پیشنهاد شخصی‌سازی شده کلیک کنید." else "Click to get a personalized recommendation.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.95f), modifier = Modifier.padding(top = 4.dp))
        }

        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(Color.White, CircleShape)
                .border(2.dp, getCartoonOutlineColor(), CircleShape)
                .clickable { onModelsClicked() }, 
            contentAlignment = Alignment.Center
        ) {
          Icon(if (isRtl) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.Black, modifier = Modifier.size(20.dp))
        }
      }
    }
  }
}

@Composable
private fun CartoonParticles(modifier: Modifier = Modifier, color: Color? = null) {
  val strokeColor = color ?: getCartoonOutlineColor().copy(alpha = 0.15f)
  Canvas(modifier = modifier) {
    val count = 12
    val seed = 42L
    val random = java.util.Random(seed)
    
    repeat(count) {
      val x = random.nextFloat() * size.width
      val y = random.nextFloat() * size.height
      val shapeSize = 10f + random.nextFloat() * 10f
      
      when (random.nextInt(4)) {
        0 -> drawCircle(strokeColor, radius = shapeSize / 2, center = Offset(x, y), style = Stroke(1.5f))
        1 -> drawRect(strokeColor, topLeft = Offset(x, y), size = Size(shapeSize, shapeSize), style = Stroke(1.5f))
        2 -> {
            val path = Path().apply {
                moveTo(x, y - shapeSize / 2)
                lineTo(x + shapeSize / 2, y + shapeSize / 2)
                lineTo(x - shapeSize / 2, y + shapeSize / 2)
                close()
            }
            drawPath(path, strokeColor, style = Stroke(1.5f))
        }
        3 -> {
            val path = Path().apply {
                for (i in 0 until 5) {
                    val angle = Math.toRadians((i * 144).toDouble())
                    val sx = x + Math.cos(angle) * shapeSize / 2
                    val sy = y + Math.sin(angle) * shapeSize / 2
                    if (i == 0) moveTo(sx.toFloat(), sy.toFloat()) else lineTo(sx.toFloat(), sy.toFloat())
                }
                close()
            }
            drawPath(path, strokeColor, style = Stroke(1.5f))
        }
      }
    }
  }
}
