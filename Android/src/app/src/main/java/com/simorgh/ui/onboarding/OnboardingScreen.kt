package com.simorgh.ui.onboarding

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.Task
import com.simorgh.ui.common.modelitem.ModelItem
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.common.deviceMemoryInGb
import com.simorgh.ui.common.humanReadableSize
import kotlinx.coroutines.delay
import java.util.*

private val SimorghOrange = Color(0xFFFF6D00)


@Composable
fun OnboardingScreen(
  modelManagerViewModel: ModelManagerViewModel,
  onFinish: () -> Unit,
  onStartChat: (Task, Model) -> Unit
) {
  // Saveable, not just remember: rotating the phone (or process death) recreated the
  // composition and reset onboarding to the welcome stage, losing the user's choices.
  // Stage/options/model are stored by name and restored defensively (unknown names from
  // an older app version are dropped instead of crashing).
  var currentStageName by rememberSaveable { mutableStateOf(OnboardingStage.WELCOME.name) }
  val currentStage = onboardingStageFromName(currentStageName)
  val selectedOptions =
    rememberSaveable(saver = onboardingOptionsSaver) { mutableStateListOf<OnboardingOption>() }
  var recommendedModelName by rememberSaveable { mutableStateOf<String?>(null) }
  val uiState by modelManagerViewModel.uiState.collectAsState()
  // The recommended model always comes from the ViewModel's task list, so it can be
  // re-derived by name after recreation instead of being lost with the composition.
  val recommendedModel =
    recommendedModelName?.let { name ->
      uiState.tasks.firstNotNullOfOrNull { task -> task.models.find { it.name == name } }
    }
  var isInstalling by remember { mutableStateOf(false) }

  Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    AnimatedContent(
      targetState = currentStage,
      transitionSpec = {
        fadeIn(animationSpec = tween(500)) togetherWith fadeOut(animationSpec = tween(500))
      },
      label = "OnboardingStage"
    ) { stage ->
      when (stage) {
        OnboardingStage.WELCOME -> WelcomeStage(onNext = { currentStageName = OnboardingStage.PERSONALIZATION.name })
        OnboardingStage.PERSONALIZATION -> PersonalizationStage(
          onNext = { options ->
            selectedOptions.clear()
            selectedOptions.addAll(options)
            currentStageName = OnboardingStage.ANALYSIS.name
          },
          onSkip = {
            modelManagerViewModel.dataStoreRepository.setOnboardingCompleted(true)
            onFinish()
          }
        )
        OnboardingStage.ANALYSIS -> AnalysisStage(
          modelManagerViewModel = modelManagerViewModel,
          selectedOptions = selectedOptions,
          onFinished = { model ->
            recommendedModelName = model?.name
            currentStageName = OnboardingStage.RECOMMENDATION.name
          }
        )
        OnboardingStage.RECOMMENDATION -> RecommendationStage(
          recommendedModel = recommendedModel,
          modelManagerViewModel = modelManagerViewModel,
          selectedOptions = selectedOptions,
          onStartChat = {
            recommendedModel?.let { model ->
              val task = modelManagerViewModel.uiState.value.tasks.find { t -> t.models.any { it.name == model.name } }
              if (task != null) {
                onStartChat(task, model)
              } else {
                onFinish()
              }
            }
          },
          onMaybeLater = {
            modelManagerViewModel.dataStoreRepository.setRecommendedModelName(recommendedModel?.name)
            modelManagerViewModel.dataStoreRepository.setUserOnboardingChoices(selectedOptions.map { it.name })
            modelManagerViewModel.dataStoreRepository.setOnboardingCompleted(true)
            onFinish()
          }
        )
      }
    }
  }
}

enum class OnboardingStage {
  WELCOME, PERSONALIZATION, ANALYSIS, RECOMMENDATION
}

enum class OnboardingOption(val tag: String, val labelRes: Int) {
  MULTILINGUAL("multilingual", R.string.onboarding_multilingual),
  STRONG_LOGIC("heavyweight", R.string.onboarding_strong_logic),
  PERSIAN("multilingual", R.string.onboarding_persian_language),
  SPEED("lightweight", R.string.onboarding_speed_and_lightness),
  MULTIMODAL("vision", R.string.onboarding_multimodal)
}

internal fun onboardingStageFromName(name: String?): OnboardingStage =
  OnboardingStage.values().firstOrNull { it.name == name } ?: OnboardingStage.WELCOME

internal fun onboardingOptionsFromNames(names: List<String>): List<OnboardingOption> =
  names.mapNotNull { name -> OnboardingOption.values().firstOrNull { it.name == name } }

private val onboardingOptionsSaver =
  listSaver<SnapshotStateList<OnboardingOption>, String>(
    save = { options -> options.map { it.name } },
    restore = { names ->
      mutableStateListOf<OnboardingOption>().apply { addAll(onboardingOptionsFromNames(names)) }
    },
  )

@Composable
fun WelcomeStage(onNext: () -> Unit) {
  var startAnimation by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(100)
    startAnimation = true
  }

  val scale by animateFloatAsState(
    targetValue = if (startAnimation) 1.1f else 0.8f,
    animationSpec = tween(1500, easing = FastOutSlowInEasing),
    label = "IconScale"
  )

  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(300.dp)) {
      val gradientScale by animateFloatAsState(
        targetValue = if (startAnimation) 3f else 0f,
        animationSpec = tween(2000, easing = LinearOutSlowInEasing),
        label = "GradientScale"
      )
      Box(
        modifier = Modifier
          .size(100.dp)
          .scale(gradientScale)
          .background(
            Brush.radialGradient(
              listOf(SimorghOrange.copy(alpha = 0.25f), Color.Transparent)
            ),
            CircleShape
          )
      )

      Image(
        painter = painterResource(R.drawable.ic_app_logo),
        contentDescription = null,
        modifier = Modifier.size(140.dp).scale(scale)
      )

      if (startAnimation) {
        OneTimeWanderingShapes()
      }
    }

    Spacer(modifier = Modifier.height(48.dp))

    Text(
      text = stringResource(R.string.onboarding_welcome_title),
      style = MaterialTheme.typography.headlineMedium,
      fontWeight = FontWeight.Black,
      textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(64.dp))

    Button(
      onClick = onNext,
      colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange),
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(2.dp, getCartoonOutlineColor()),
      modifier = Modifier.fillMaxWidth().height(64.dp).shadow(8.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
    ) {
      Text(stringResource(R.string.next), fontWeight = FontWeight.Black, fontSize = 20.sp)
    }
  }
}

@Composable
fun OneTimeWanderingShapes() {
  val random = remember { java.util.Random(42) }
  val shapeData = remember {
    List(15) {
      val angle = random.nextFloat() * 2 * Math.PI
      val distance = 150f + random.nextFloat() * 150f
      val targetX = (Math.cos(angle) * distance).toFloat()
      val targetY = (Math.sin(angle) * distance).toFloat()
      
      object {
        val targetX = targetX
        val targetY = targetY
        val rotation = random.nextFloat() * 360f
        val size = 10f + random.nextFloat() * 15f
        val delay = random.nextInt(500)
      }
    }
  }

  shapeData.forEach { data ->
    val animState = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
      delay(data.delay.toLong())
      animState.animateTo(
        targetValue = 1f,
        animationSpec = tween(1200, easing = EaseOutBack)
      )
    }

    val currentX = data.targetX * animState.value
    val currentY = data.targetY * animState.value
    val alpha = if (animState.value < 0.1f) animState.value * 10f else 1f

    Canvas(modifier = Modifier.offset(x = currentX.dp, y = currentY.dp)) {
      val path = Path().apply {
        moveTo(0f, -data.size)
        lineTo(data.size, data.size)
        lineTo(-data.size, data.size)
        close()
      }
      rotate(data.rotation + animState.value * 180f) {
        drawPath(path, SimorghOrange.copy(alpha = alpha), style = Stroke(2.dp.toPx()))
      }
    }
  }
}

@Composable
fun PersonalizationStage(onNext: (List<OnboardingOption>) -> Unit, onSkip: () -> Unit) {
  val options = OnboardingOption.values()
  val selected =
    rememberSaveable(saver = onboardingOptionsSaver) { mutableStateListOf<OnboardingOption>() }

  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Spacer(modifier = Modifier.height(48.dp))
    Text(
      text = stringResource(R.string.onboarding_personalization_title),
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Black,
      textAlign = TextAlign.Center,
      lineHeight = 32.sp
    )
    Spacer(modifier = Modifier.height(32.dp))

    options.forEach { option ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp)
          .shadow(4.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
          .clip(RoundedCornerShape(24.dp))
          .background(MaterialTheme.colorScheme.surface)
          .border(
            BorderStroke(if (selected.contains(option)) 2.5.dp else 1.5.dp, if (selected.contains(option)) SimorghOrange else getCartoonOutlineColor()),
            RoundedCornerShape(24.dp)
          )
          .clickable {
            if (selected.contains(option)) selected.remove(option) else selected.add(option)
          }
          .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Checkbox(
          checked = selected.contains(option),
          onCheckedChange = null,
          colors = CheckboxDefaults.colors(checkedColor = SimorghOrange)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = stringResource(option.labelRes), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
      }
    }

    Spacer(modifier = Modifier.weight(1f))
    Spacer(modifier = Modifier.height(32.dp))

    Button(
      onClick = { onNext(selected.toList()) },
      colors = ButtonDefaults.buttonColors(containerColor = SimorghOrange),
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(2.dp, getCartoonOutlineColor()),
      modifier = Modifier.fillMaxWidth().height(64.dp).shadow(8.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
    ) {
      Text(stringResource(R.string.next), fontWeight = FontWeight.Black, fontSize = 20.sp)
    }
    TextButton(onClick = onSkip, modifier = Modifier.padding(top = 8.dp)) {
      Text(stringResource(R.string.onboarding_skip), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Black)
    }
  }
}

@Composable
fun AnalysisStage(
  modelManagerViewModel: ModelManagerViewModel,
  selectedOptions: List<OnboardingOption>,
  onFinished: (Model?) -> Unit
) {
  val context = LocalContext.current
  LaunchedEffect(Unit) {
    delay(4000)
    val allModels = modelManagerViewModel.getAllModels()
    val recommended = findBestModelForOnboarding(allModels, selectedOptions, context)
    // allModels can still be empty here (allowlist not loaded yet, or it
    // failed to load); first() crashed onboarding after the analysis delay.
    // RecommendationStage already handles a null recommended model.
    onFinished(recommended ?: allModels.firstOrNull())
  }

  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    RadarAnimation()
    Spacer(modifier = Modifier.height(48.dp))
    Text(
      text = stringResource(R.string.onboarding_analysis_title),
      style = MaterialTheme.typography.titleLarge,
      textAlign = TextAlign.Center,
      fontWeight = FontWeight.Black
    )
    Spacer(modifier = Modifier.height(32.dp))
    Box(modifier = Modifier.fillMaxWidth().height(16.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).border(1.5.dp, getCartoonOutlineColor(), CircleShape)) {
        val infiniteTransition = rememberInfiniteTransition(label = "progress")
        val progressX by infiniteTransition.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
            label = "progressAnim"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .fillMaxHeight()
                .offset(x = (progressX * 200).dp)
                .background(SimorghOrange, CircleShape)
                .border(1.5.dp, getCartoonOutlineColor(), CircleShape)
        )
    }
  }
}

@Composable
fun RadarAnimation() {
  val infiniteTransition = rememberInfiniteTransition(label = "radar")
  val radius by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 120f,
    animationSpec = infiniteRepeatable(tween(2500, easing = LinearEasing), RepeatMode.Restart),
    label = "radius"
  )
  val alpha by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = 0f,
    animationSpec = infiniteRepeatable(tween(2500, easing = LinearEasing), RepeatMode.Restart),
    label = "alpha"
  )

  Box(contentAlignment = Alignment.Center, modifier = Modifier.size(250.dp)) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCircle(SimorghOrange, radius = radius.dp.toPx(), center = center, alpha = alpha, style = Stroke(3.dp.toPx()))
      drawCircle(SimorghOrange, radius = (radius * 0.6f).dp.toPx(), center = center, alpha = if (radius > 40) alpha * 0.8f else 0f, style = Stroke(2.dp.toPx()))
      drawCircle(SimorghOrange, radius = (radius * 0.3f).dp.toPx(), center = center, alpha = if (radius > 80) alpha * 0.6f else 0f, style = Stroke(1.5.dp.toPx()))
    }
    // Icon removed as requested
  }
}

@Composable
fun RecommendationStage(
  recommendedModel: Model?,
  modelManagerViewModel: ModelManagerViewModel,
  selectedOptions: List<OnboardingOption>,
  onStartChat: () -> Unit,
  onMaybeLater: () -> Unit
) {
  val context = LocalContext.current
  val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
  val uiState by modelManagerViewModel.uiState.collectAsState()
  val downloadStatus = recommendedModel?.let { uiState.modelDownloadStatus[it.name] }
  val isDownloaded = downloadStatus?.status == ModelDownloadStatusType.SUCCEEDED
  val isDownloading = downloadStatus?.status == ModelDownloadStatusType.IN_PROGRESS ||
                      downloadStatus?.status == ModelDownloadStatusType.PARTIALLY_DOWNLOADED
  val isUnzipping = downloadStatus?.status == ModelDownloadStatusType.UNZIPPING

  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Surface(color = SimorghOrange, shape = RoundedCornerShape(12.dp), border = BorderStroke(2.dp, getCartoonOutlineColor())) {
      Text(
        text = stringResource(R.string.onboarding_best_recommendation),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Black,
        color = Color.White
      )
    }
    Spacer(modifier = Modifier.height(24.dp))

    recommendedModel?.let { model ->
      val task = uiState.tasks.find { t -> t.models.any { it.name == model.name } }
      ModelItem(
        model = model,
        task = task,
        modelManagerViewModel = modelManagerViewModel,
        onModelClicked = { onStartChat() },
        onBenchmarkClicked = {},
        expanded = true,
        showDeleteButton = false,
        showBenchmarkButton = false,
        downloadStatus = downloadStatus
      )
      
      // Handle onboarding completion when download starts or model is already downloaded.
      LaunchedEffect(downloadStatus?.status) {
        if (downloadStatus?.status == ModelDownloadStatusType.IN_PROGRESS || 
            downloadStatus?.status == ModelDownloadStatusType.SUCCEEDED) {
          modelManagerViewModel.dataStoreRepository.setRecommendedModelName(recommendedModel.name)
          modelManagerViewModel.dataStoreRepository.setUserOnboardingChoices(selectedOptions.map { it.name })
          modelManagerViewModel.dataStoreRepository.setOnboardingCompleted(true)
        }
      }
    }

    Spacer(modifier = Modifier.height(32.dp))

    if (!isDownloading && !isDownloaded && !isUnzipping) {
      TextButton(onClick = onMaybeLater) {
        Text(stringResource(R.string.onboarding_maybe_later), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Black)
      }
    } else if (isDownloaded) {
      TextButton(onClick = onMaybeLater) {
        Text(stringResource(R.string.next), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Black)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRow(horizontalArrangement: Arrangement.Horizontal, modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier = modifier, horizontalArrangement = horizontalArrangement) {
        content()
    }
}

internal fun getLocalizedTag(tag: String, isRtl: Boolean): String {
    if (!isRtl) return tag
    return when (tag.lowercase()) {
        "lightweight" -> "سبک"
        "heavyweight" -> "سنگین"
        "coding" -> "کدنویسی"
        "multilingual" -> "چند زبانه"
        "translation" -> "ترجمه"
        "vision" -> "بینایی"
        "audio" -> "شنوایی"
        "tool_use" -> "ابزار محور"
        else -> tag
    }
}

private fun findBestModelForOnboarding(models: List<Model>, options: List<OnboardingOption>, context: android.content.Context): Model? {
  val activityManager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
  val memoryInfo = android.app.ActivityManager.MemoryInfo()
  activityManager.getMemoryInfo(memoryInfo)
  val totalMemGb = deviceMemoryInGb(memoryInfo)

  val filteredByRam = models.filter { (it.minDeviceMemoryInGb ?: 0).toFloat() <= totalMemGb }
  val targetPool = if (filteredByRam.isEmpty()) models else filteredByRam

  if (options.isEmpty()) {
    return targetPool.find { it.bestForTaskIds.contains("llm_chat") } ?: targetPool.firstOrNull()
  }

  val targetTags = options.map { it.tag }.toSet()
  return targetPool.maxByOrNull { model ->
    model.tags.count { it in targetTags }
  }
}
