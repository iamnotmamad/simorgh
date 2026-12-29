package com.simorgh.ui.navigation

import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.EaseOutExpo
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.simorgh.SimorghEvent
import com.simorgh.customtasks.common.CustomTaskData
import com.simorgh.customtasks.common.CustomTaskDataForBuiltinTask
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.Task
import com.simorgh.data.isLegacyTasks
import com.simorgh.firebaseAnalytics
import com.simorgh.ui.benchmark.BenchmarkScreen
import com.simorgh.ui.common.ErrorDialog
import com.simorgh.ui.common.ModelPageAppBar
import com.simorgh.ui.common.chat.ModelDownloadStatusInfoPanel
import com.simorgh.ui.home.HomeScreen
import com.simorgh.ui.home.PromoScreenGm4
import com.simorgh.ui.modelmanager.GlobalModelManager
import com.simorgh.ui.modelmanager.ModelInitializationStatusType
import com.simorgh.ui.modelmanager.ModelManager
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.notifications.NotificationsScreen
import com.simorgh.ui.onboarding.OnboardingScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "AGGalleryNavGraph"
private const val ROUTE_HOMESCREEN = "homepage"
private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_MODEL_LIST = "model_list"
private const val ROUTE_MODEL = "route_model"
private const val ROUTE_BENCHMARK = "benchmark"
private const val ROUTE_MODEL_MANAGER = "model_manager"
private const val ROUTE_NOTIFICATIONS = "notifications"
private const val ROUTE_TOOLS = "tools"
private const val ROUTE_ABOUT_US = "about_us"
private const val ENTER_ANIMATION_DURATION_MS = 500
private val ENTER_ANIMATION_EASING = EaseOutExpo
private const val ENTER_ANIMATION_DELAY_MS = 100

private const val EXIT_ANIMATION_DURATION_MS = 500
private val EXIT_ANIMATION_EASING = EaseOutExpo

private fun enterTween(): FiniteAnimationSpec<IntOffset> {
  return tween(
    ENTER_ANIMATION_DURATION_MS,
    easing = ENTER_ANIMATION_EASING,
    delayMillis = ENTER_ANIMATION_DELAY_MS,
  )
}

private fun exitTween(): FiniteAnimationSpec<IntOffset> {
  return tween(EXIT_ANIMATION_DURATION_MS, easing = EXIT_ANIMATION_EASING)
}

private fun AnimatedContentTransitionScope<*>.slideEnter(): EnterTransition {
  return slideIntoContainer(
    animationSpec = enterTween(),
    towards = AnimatedContentTransitionScope.SlideDirection.Left,
  )
}

private fun AnimatedContentTransitionScope<*>.slideExit(): ExitTransition {
  return slideOutOfContainer(
    animationSpec = exitTween(),
    towards = AnimatedContentTransitionScope.SlideDirection.Right,
  )
}

private fun AnimatedContentTransitionScope<*>.slideUpEnter(): EnterTransition {
  return slideIntoContainer(
    animationSpec = enterTween(),
    towards = AnimatedContentTransitionScope.SlideDirection.Up,
  )
}

private fun AnimatedContentTransitionScope<*>.slideDownExit(): ExitTransition {
  return slideOutOfContainer(
    animationSpec = exitTween(),
    towards = AnimatedContentTransitionScope.SlideDirection.Down,
  )
}

/** Navigation routes. */
@Composable
fun SimorghNavHost(
  navController: NavHostController,
  modifier: Modifier = Modifier,
  modelManagerViewModel: ModelManagerViewModel,
  pendingDeeplink: StateFlow<Uri?>,
  onDeeplinkConsumed: () -> Unit,
) {
  val lifecycleOwner = LocalLifecycleOwner.current
  var showModelManager by remember { mutableStateOf(false) }
  var pickedTask by remember { mutableStateOf<Task?>(null) }
  var enableHomeScreenAnimation by remember { mutableStateOf(true) }
  var enableModelListAnimation by remember { mutableStateOf(true) }
  var lastNavigatedModelName = remember { "" }
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()

  // Track whether app is in foreground.
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START,
        Lifecycle.Event.ON_RESUME -> {
          modelManagerViewModel.setAppInForeground(foreground = true)
        }
        Lifecycle.Event.ON_STOP,
        Lifecycle.Event.ON_PAUSE -> {
          modelManagerViewModel.setAppInForeground(foreground = false)
        }
        else -> {
          /* Do nothing for other events */
        }
      }
    }

    lifecycleOwner.lifecycle.addObserver(observer)

    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  NavHost(
    navController = navController,
    startDestination = if (modelManagerViewModel.dataStoreRepository.isOnboardingCompleted()) ROUTE_HOMESCREEN else ROUTE_ONBOARDING,
    enterTransition = { EnterTransition.None },
    exitTransition = { ExitTransition.None },
  ) {
    // Onboarding screen.
    composable(route = ROUTE_ONBOARDING) {
      OnboardingScreen(
        modelManagerViewModel = modelManagerViewModel,
        onFinish = {
          navController.navigate(ROUTE_HOMESCREEN) {
            popUpTo(ROUTE_ONBOARDING) { inclusive = true }
          }
        },
        onStartChat = { task, model ->
          navController.navigate(ROUTE_HOMESCREEN) {
            popUpTo(ROUTE_ONBOARDING) { inclusive = true }
          }
          navController.navigate("$ROUTE_MODEL/${task.id}/${Uri.encode(model.name)}")
        }
      )
    }

    // Home screen.
    composable(route = ROUTE_HOMESCREEN) {
      // Create a state to trigger PromoScreen fade in animation.
      val promoId = "gm4"
      Box(modifier = modifier.fillMaxSize()) {
        var promoDismissed by remember { mutableStateOf(false) }

        val homeScreenContent: @Composable () -> Unit = {
          HomeScreen(
            modelManagerViewModel = modelManagerViewModel,
            tosViewModel = hiltViewModel(),
            enableAnimation = enableHomeScreenAnimation,
            navigateToTaskScreen = { task ->
              // Find a downloaded model, or just use the first available one to enter the chat screen.
              val model = task.models.firstOrNull { m ->
                modelManagerUiState.modelDownloadStatus[m.name]?.status == ModelDownloadStatusType.SUCCEEDED
              } ?: task.models.firstOrNull() ?: modelManagerUiState.tasks.flatMap { it.models }.firstOrNull()

              if (model != null) {
                navController.navigate("$ROUTE_MODEL/${task.id}/${Uri.encode(model.name)}")
              }
              firebaseAnalytics?.logEvent(
                SimorghEvent.CAPABILITY_SELECT.id,
                Bundle().apply { putString("capability_name", task.id) },
              )
            },
            onModelsClicked = { navController.navigate("$ROUTE_MODEL_MANAGER?initialTab=1") },
            onNotificationsClicked = { navController.navigate(ROUTE_NOTIFICATIONS) },
            onToolsClicked = { navController.navigate(ROUTE_TOOLS) },
            onAboutUsClicked = { navController.navigate(ROUTE_ABOUT_US) },
            onBenchmarkClicked = { bestModel ->
              val selectedModel = modelManagerUiState.selectedModel
              val modelToBenchmark = if (selectedModel.name != "empty" && modelManagerUiState.modelDownloadStatus[selectedModel.name]?.status == ModelDownloadStatusType.SUCCEEDED) {
                selectedModel
              } else if (bestModel != null && modelManagerUiState.modelDownloadStatus[bestModel.name]?.status == ModelDownloadStatusType.SUCCEEDED) {
                bestModel
              } else {
                modelManagerViewModel.getAllDownloadedModels().firstOrNull()
              }

              if (modelToBenchmark != null) {
                navController.navigate("$ROUTE_BENCHMARK/${Uri.encode(modelToBenchmark.name)}")
              } else {
                navController.navigate("$ROUTE_MODEL_MANAGER?initialTab=1")
              }
            },
            gm4 = false,
          )
        }

        // Show home page directly.
        homeScreenContent()
      }
    }

    // Model list.
    composable(
      route = ROUTE_MODEL_LIST,
      enterTransition = {
        if (initialState.destination.route == ROUTE_HOMESCREEN) {
          slideEnter()
        } else {
          EnterTransition.None
        }
      },
      exitTransition = {
        if (targetState.destination.route == ROUTE_HOMESCREEN) {
          slideExit()
        } else {
          ExitTransition.None
        }
      },
    ) {
      pickedTask?.let {
        ModelManager(
          viewModel = modelManagerViewModel,
          task = it,
          enableAnimation = enableModelListAnimation,
          onModelClicked = { model ->
            navController.navigate("$ROUTE_MODEL/${it.id}/${Uri.encode(model.name)}")
          },
          onBenchmarkClicked = { model ->
            firebaseAnalytics?.logEvent(
              SimorghEvent.CAPABILITY_SELECT.id,
              Bundle().apply { putString("capability_name", "benchmark_${model.name}") },
            )
            navController.navigate("$ROUTE_BENCHMARK/${Uri.encode(model.name)}")
          },
          navigateUp = {
            enableHomeScreenAnimation = false
            navController.navigateUp()
          },
        )
      }
    }

    // Model page.
    composable(
      route = "$ROUTE_MODEL/{taskId}/{modelName}?query={query}",
      arguments =
        listOf(
          navArgument("taskId") { type = NavType.StringType },
          navArgument("modelName") { type = NavType.StringType },
          navArgument("query") {
            type = NavType.StringType
            nullable = true
            defaultValue = null
          },
        ),
      enterTransition = { slideEnter() },
      exitTransition = { slideExit() },
    ) { backStackEntry ->
      val modelName = backStackEntry.arguments?.getString("modelName") ?: ""
      val taskId = backStackEntry.arguments?.getString("taskId") ?: ""
      val queryParam = backStackEntry.arguments?.getString("query")
      val scope = rememberCoroutineScope()
      val context = LocalContext.current

      modelManagerViewModel.getModelByName(name = modelName)?.let { initialModel ->
        if (lastNavigatedModelName != modelName) {
          modelManagerViewModel.selectModel(initialModel)
          lastNavigatedModelName = modelName
        }

        val customTask = modelManagerViewModel.getCustomTaskByTaskId(id = taskId)
        if (customTask != null) {
          if (isLegacyTasks(customTask.task.id)) {
            customTask.MainScreen(
              data =
                CustomTaskDataForBuiltinTask(
                  modelManagerViewModel = modelManagerViewModel,
                  onNavUp = {
                    enableModelListAnimation = false
                    lastNavigatedModelName = ""
                    navController.navigateUp()
                  },
                  initialQuery = queryParam,
                )
            )
          } else {
            var disableAppBarControls by remember { mutableStateOf(false) }
            var hideTopBar by remember { mutableStateOf(false) }
            var customNavigateUpCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
            CustomTaskScreen(
              task = customTask.task,
              modelManagerViewModel = modelManagerViewModel,
              onNavigateUp = {
                if (customNavigateUpCallback != null) {
                  customNavigateUpCallback?.invoke()
                } else {
                  enableModelListAnimation = false
                  lastNavigatedModelName = ""
                  navController.navigateUp()

                  // clean up all models.
                  for (curModel in customTask.task.models) {
                    val instanceToCleanUp = curModel.instance
                    scope.launch(Dispatchers.Default) {
                      modelManagerViewModel.cleanupModel(
                        context = context,
                        task = customTask.task,
                        model = curModel,
                        instanceToCleanUp = instanceToCleanUp,
                      )
                    }
                  }
                }
              },
              disableAppBarControls = disableAppBarControls,
              hideTopBar = hideTopBar,
              useThemeColor = customTask.task.useThemeColor,
            ) { bottomPadding ->
              customTask.MainScreen(
                data =
                  CustomTaskData(
                    modelManagerViewModel = modelManagerViewModel,
                    bottomPadding = bottomPadding,
                    setAppBarControlsDisabled = { disableAppBarControls = it },
                    setTopBarVisible = { hideTopBar = !it },
                    setCustomNavigateUpCallback = { customNavigateUpCallback = it },
                  )
              )
            }
          }
        } else if (modelManagerUiState.tasks.isNotEmpty()) {
          // Unknown task id: rendering nothing left a blank screen with no
          // app bar, only the system back gesture as a way out.
          LaunchedEffect(taskId) {
            lastNavigatedModelName = ""
            navController.navigateUp()
          }
        }
      } ?: run {
        // The model can disappear while this route sits in the back stack
        // (e.g. a deeplink pushes the model manager over the chat and the
        // imported model being chatted with is deleted there). Once tasks
        // are loaded, a missing model is final, not still-loading: go back
        // instead of showing a blank screen.
        if (modelManagerUiState.tasks.isNotEmpty()) {
          LaunchedEffect(modelName) {
            lastNavigatedModelName = ""
            navController.navigateUp()
          }
        }
      }
    }

    // Global model manager page.
    composable(
      route = "$ROUTE_MODEL_MANAGER?initialTab={initialTab}",
      arguments = listOf(
          navArgument("initialTab") {
              type = NavType.IntType
              defaultValue = 0
          }
      ),
      enterTransition = {
        if (
          initialState.destination.route?.startsWith(ROUTE_BENCHMARK) == true ||
            initialState.destination.route?.startsWith(ROUTE_MODEL) == true
        ) {
          null
        } else {
          slideUpEnter()
        }
      },
      exitTransition = {
        if (
          targetState.destination.route?.startsWith(ROUTE_BENCHMARK) == true ||
            targetState.destination.route?.startsWith(ROUTE_MODEL) == true
        ) {
          null
        } else {
          slideDownExit()
        }
      },
    ) { backStackEntry ->
      val initialTab = backStackEntry.arguments?.getInt("initialTab") ?: 0
      GlobalModelManager(
        viewModel = modelManagerViewModel,
        initialTab = initialTab,
        navigateUp = {
          enableHomeScreenAnimation = false
          navController.navigateUp()
        },
        onModelSelected = { task, model ->
          navController.navigate("$ROUTE_MODEL/${task.id}/${Uri.encode(model.name)}")
        },
        onBenchmarkClicked = { model ->
          firebaseAnalytics?.logEvent(
            SimorghEvent.CAPABILITY_SELECT.id,
            Bundle().apply { putString("capability_name", "benchmark_${model.name}") },
          )
          navController.navigate("$ROUTE_BENCHMARK/${Uri.encode(model.name)}")
        },
      )
    }

    // Notifications page.
    composable(
      route = ROUTE_NOTIFICATIONS,
      enterTransition = { slideUpEnter() },
      exitTransition = { slideDownExit() },
    ) {
      NotificationsScreen(navigateUp = { navController.navigateUp() })
    }

    // Tools page.
    composable(
      route = ROUTE_TOOLS,
      enterTransition = { slideUpEnter() },
      exitTransition = { slideDownExit() },
    ) {
      com.simorgh.ui.tools.ToolsScreen(
        modelManagerViewModel = modelManagerViewModel,
        navigateToTask = { task ->
          // Always navigate directly to the model page, skipping the model selection list.
          val model = task.models.firstOrNull { m ->
            modelManagerUiState.modelDownloadStatus[m.name]?.status == ModelDownloadStatusType.SUCCEEDED
          } ?: task.models.firstOrNull() ?: modelManagerUiState.tasks.flatMap { it.models }.firstOrNull()

          if (model != null) {
            navController.navigate("$ROUTE_MODEL/${task.id}/${Uri.encode(model.name)}")
          }
        },
        navigateUp = { navController.navigateUp() }
      )
    }

    // About Us page.
    composable(
      route = ROUTE_ABOUT_US,
      enterTransition = { slideUpEnter() },
      exitTransition = { slideDownExit() },
    ) {
      com.simorgh.ui.home.AboutUsScreen(onBack = { navController.navigateUp() })
    }

    // Benchmark creation page.
    composable(
      route = "$ROUTE_BENCHMARK/{modelName}",
      arguments = listOf(navArgument("modelName") { type = NavType.StringType }),
      enterTransition = { slideEnter() },
      exitTransition = { slideExit() },
    ) { backStackEntry ->
      val modelName = backStackEntry.arguments?.getString("modelName") ?: ""

      modelManagerViewModel.getModelByName(name = modelName)?.let { model ->
        BenchmarkScreen(
          initialModel = model,
          modelManagerViewModel = modelManagerViewModel,
          onBackClicked = {
            enableModelListAnimation = false
            navController.navigateUp()
          },
        )
      } ?: run {
        // Same missing-model case as the model route: once tasks are
        // loaded, go back instead of a blank screen.
        if (modelManagerUiState.tasks.isNotEmpty()) {
          LaunchedEffect(modelName) { navController.navigateUp() }
        }
      }
    }
  }

  // Handle incoming deep links. The pending link is observable state (set by
  // MainActivity on create and onNewIntent), so a notification tap while the
  // app is running navigates immediately instead of waiting for an unrelated
  // recomposition to re-read activity.intent. Wait until the model manager
  // has been initialized and the tasks are available.
  val pendingDeeplinkValue by pendingDeeplink.collectAsState()
  LaunchedEffect(pendingDeeplinkValue, modelManagerUiState.tasks.isNotEmpty()) {
    val data = pendingDeeplinkValue
    if (data != null && modelManagerUiState.tasks.isNotEmpty()) {
      onDeeplinkConsumed()
      val uriStr = data.toString()
      Log.d(TAG, "navigation link clicked: $data")
      // 1. Precise model deep links: simorgh://model/<taskId>/<modelName>
      if (uriStr.startsWith("simorgh://model/")) {
        if (data.pathSegments.size == 2) {
          val taskId = data.pathSegments[0]
          val modelName = data.pathSegments[1]
          val queryStr = data.getQueryParameter("query")
          // The task id can come from a model-scheduled reminder or a push
          // payload, so it may name a task that does not exist. Navigating
          // anyway landed on the model route with no custom task to render:
          // a blank screen with only the system back gesture as a way out.
          // Stay on the current screen instead, like an unknown model does.
          if (modelManagerViewModel.getCustomTaskByTaskId(id = taskId) == null) {
            Log.e(TAG, "Deep link task not found: $taskId")
          } else {
            modelManagerViewModel.getModelByName(name = modelName)?.let { model ->
              val route =
                if (!queryStr.isNullOrEmpty()) {
                  "$ROUTE_MODEL/${Uri.encode(taskId)}/${Uri.encode(model.name)}?query=${Uri.encode(queryStr)}"
                } else {
                  "$ROUTE_MODEL/${Uri.encode(taskId)}/${Uri.encode(model.name)}"
                }
              navController.navigate(route)
            }
          }
        } else {
          Log.e(TAG, "Malformed deep link URI received: $data")
        }
      } else if (uriStr == "simorgh://global_model_manager") {
        navController.navigate(ROUTE_MODEL_MANAGER)
      } else {
        // 2. Dynamic task-level deep links: simorgh://<taskId>
        val host = data.host
        if (host != null) {
          val queryStr = data.getQueryParameter("query")
          val task = modelManagerUiState.tasks.find { it.id == host }
          if (task != null) {
            // Pick the first successfully downloaded model or the default active model for this task
            val defaultModel =
              task.models.firstOrNull { model ->
                modelManagerUiState.modelDownloadStatus[model.name]?.status ==
                  ModelDownloadStatusType.SUCCEEDED
              } ?: task.models.firstOrNull()

            if (defaultModel != null) {
              val route =
                if (!queryStr.isNullOrEmpty()) {
                  "$ROUTE_MODEL/${task.id}/${Uri.encode(defaultModel.name)}?query=${Uri.encode(queryStr)}"
                } else {
                  "$ROUTE_MODEL/${task.id}/${Uri.encode(defaultModel.name)}"
                }
              navController.navigate(route)
            } else {
              Log.e(TAG, "No available model found for task: $host")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CustomTaskScreen(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  disableAppBarControls: Boolean,
  hideTopBar: Boolean,
  useThemeColor: Boolean,
  onNavigateUp: () -> Unit,
  content: @Composable (bottomPadding: Dp) -> Unit,
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val selectedModel = modelManagerUiState.selectedModel
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  var navigatingUp by remember { mutableStateOf(false) }
  var showErrorDialog by remember { mutableStateOf(false) }
  var appBarHeight by remember { mutableIntStateOf(0) }

  val handleNavigateUp = {
    navigatingUp = true
    onNavigateUp()
  }

  // Handle system's edge swipe.
  BackHandler { handleNavigateUp() }

  // Initialize model when model/download state changes.
  val curDownloadStatus = modelManagerUiState.modelDownloadStatus[selectedModel.name]
  LaunchedEffect(curDownloadStatus, selectedModel.name) {
    if (!navigatingUp) {
      if (curDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED) {
        Log.d(
          TAG,
          "Initializing model '${selectedModel.name}' from CustomTaskScreen launched effect",
        )
        modelManagerViewModel.initializeModel(context, task = task, model = selectedModel)
      }
    }
  }

  val modelInitializationStatus = modelManagerUiState.modelInitializationStatus[selectedModel.name]
  LaunchedEffect(modelInitializationStatus) {
    showErrorDialog = modelInitializationStatus?.status == ModelInitializationStatusType.ERROR
  }

  Scaffold(
    topBar = {
      AnimatedVisibility(
        !hideTopBar,
        enter = slideInVertically { -it },
        exit = slideOutVertically { -it },
      ) {
        ModelPageAppBar(
          task = task,
          model = selectedModel,
          modelManagerViewModel = modelManagerViewModel,
          inProgress = disableAppBarControls,
          modelPreparing = disableAppBarControls,
          shouldShowHistoryButton = false,
          useThemeColor = useThemeColor,
          modifier =
            Modifier.onGloballyPositioned { coordinates -> appBarHeight = coordinates.size.height },
          hideModelSelector = task.models.size <= 1,
          onConfigChanged = { _, _ -> },
          onBackClicked = { handleNavigateUp() },
          onModelSelected = { prevModel, newSelectedModel ->
            val instanceToCleanUp = prevModel.instance
            scope.launch(Dispatchers.Default) {
              // Clean up prev model.
              if (prevModel.name != newSelectedModel.name) {
                modelManagerViewModel.cleanupModel(
                  context = context,
                  task = task,
                  model = prevModel,
                  instanceToCleanUp = instanceToCleanUp,
                )
              }

              // Update selected model.
              Log.d(TAG, "from model picker. new: ${newSelectedModel.name}")
              modelManagerViewModel.selectModel(model = newSelectedModel)
            }
          },
        )
      }
    }
  ) { innerPadding ->
    // Calculate the target height in Dp for the content's top padding.
    val targetPaddingDp =
      if (!hideTopBar && appBarHeight > 0) {
        // Convert measured pixel height to Dp
        with(LocalDensity.current) { appBarHeight.toDp() }
      } else {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
      }

    // Animate the actual top padding value.
    val animatedTopPadding by
      animateDpAsState(
        targetValue = targetPaddingDp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "TopPaddingAnimation",
      )

    Box(
      modifier =
        Modifier.padding(
          top = if (!hideTopBar) innerPadding.calculateTopPadding() else animatedTopPadding,
          start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
          end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
        )
    ) {
      val curModelDownloadStatus = modelManagerUiState.modelDownloadStatus[selectedModel.name]
      AnimatedContent(
        targetState = curModelDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED
      ) { targetState ->
        when (targetState) {
          // Main UI when model is downloaded.
          true -> content(innerPadding.calculateBottomPadding())
          // Model download
          false ->
            ModelDownloadStatusInfoPanel(
              model = selectedModel,
              task = task,
              modelManagerViewModel = modelManagerViewModel,
            )
        }
      }
    }
  }

  if (showErrorDialog) {
    ErrorDialog(
      error = modelInitializationStatus?.error ?: "",
      onDismiss = {
        showErrorDialog = false
        onNavigateUp()
      },
    )
  }
}


