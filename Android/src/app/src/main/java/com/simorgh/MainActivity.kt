package com.simorgh

import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.animation.doOnEnd
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.theme.SimorghTheme
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

  private val modelManagerViewModel: ModelManagerViewModel by viewModels()
  private var splashScreenAboutToExit: Boolean = false

  // Deeplinks arriving via onNewIntent (notification/FCM tap while the app is
  // already running) must reach the nav graph. Reading activity.intent during
  // composition never re-ran on its own, so the tap was ignored until some
  // unrelated state change recomposed the graph -- and with the default
  // launchMode, CLEAR_TOP intents destroyed and recreated this activity,
  // losing the current screen and view-model state instead.
  private val _pendingDeeplink = MutableStateFlow<android.net.Uri?>(null)
  val pendingDeeplink: StateFlow<android.net.Uri?> = _pendingDeeplink
  private var contentSet: Boolean = false

  override fun onCreate(savedInstanceState: Bundle?) {
    // We intentionally pass null to discard the saved instance state bundle.
    // This prevents Jetpack Compose from automatically restoring the previous screen
    // and forces the app to start cleanly on the Home Screen after an OS kill.
    super.onCreate(null)

    // Debug: Dump all intent extras to see what FCM unloads
    intent.extras?.let { extras ->
      for (key in extras.keySet()) {
        Log.d(TAG, "onCreate Extra -> Key: $key, Value: ${extras.get(key)}")
      }
    }

    // Convert FCM Console data extras to intent data for GalleryNavGraph to pick up
    handleDeeplinkExtra(intent)

    fun setContent() {
      if (contentSet) {
        return
      }

      setContent {
        SimorghTheme {
          Surface(modifier = Modifier.fillMaxSize()) {
            SimorghApp(
              modelManagerViewModel = modelManagerViewModel,
              pendingDeeplink = pendingDeeplink,
              onDeeplinkConsumed = {
                _pendingDeeplink.value = null
                intent.data = null
              },
            )

            // Fade out a "mask" that has the same color as the background of the splash screen
            // to reveal the actual app content.
            var startMaskFadeout by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { startMaskFadeout = true }
            AnimatedVisibility(
              !startMaskFadeout,
              enter = fadeIn(animationSpec = snap(0)),
              exit =
                fadeOut(animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)),
            ) {
              Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
              )
            }
          }
        }
      }

      try {
        @OptIn(ExperimentalApi::class)
        ExperimentalFlags.enableBenchmark = false
      } catch (e: Throwable) {
        Log.w(TAG, "ExperimentalFlags.enableBenchmark not found in this LiteRT-LM version")
      }

      contentSet = true
    }

    modelManagerViewModel.loadModelAllowlist()

    // Show splash screen.
    val splashScreen = installSplashScreen()

    // Set the content when the system-provided splash screen is not shown.
    //
    // This is necessary on some Android versions where the splash screen is optimized away (e.g.,
    // after a force-quit) to ensure the main content is displayed immediately and correctly.
    lifecycleScope.launch {
      delay(1000)
      if (!splashScreenAboutToExit) {
        setContent()
      }
    }

    // Cross-fade transition from the splash screen to the main content.
    //
    // The logic performs the following key actions:
    // 1. Synchronizes Timing: It calculates the remaining duration of the default icon
    //    animation. It then delays its own animations to ensure the custom fade-out begins just
    //    before the original icon animation would have finished.
    // 2. Initiates a cross-fade:
    //    - Fade out the splash screen.
    //    - Fade in the main content.
    // 3. Cleans up: An `onEnd` listener on the fade-out animator calls
    //    `splashScreenView.remove()` to properly remove the splash screen from the view hierarchy
    //    once it's fully transparent.
    splashScreen.setOnExitAnimationListener { splashScreenView ->
      splashScreenAboutToExit = true

      val now = System.currentTimeMillis()
      val iconAnimationStartMs = splashScreenView.iconAnimationStartMillis
      val duration = splashScreenView.iconAnimationDurationMillis
      val fadeOut = ObjectAnimator.ofFloat(splashScreenView.view, View.ALPHA, 1f, 0f)
      fadeOut.interpolator = DecelerateInterpolator()
      fadeOut.duration = 300L
      fadeOut.doOnEnd { splashScreenView.remove() }
      lifecycleScope.launch {
        val setContentDelay = duration - (now - iconAnimationStartMs) - 300
        if (setContentDelay > 0) {
          delay(setContentDelay)
        }
        setContent()
        fadeOut.start()
      }
    }

    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      // Fix for three-button nav not properly going edge-to-edge.
      // See: https://issuetracker.google.com/issues/298296168
      window.isNavigationBarContrastEnforced = false
    }
    // Keep the screen on while the app is running for better demo experience.
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)

    // Debug: Dump all intent extras to see what FCM unloads
    intent.extras?.let { extras ->
      for (key in extras.keySet()) {
        Log.d(TAG, "onNewIntent Extra -> Key: $key, Value: ${extras.get(key)}")
      }
    }

    handleDeeplinkExtra(intent)
  }

  /**
   * Handles the "deeplink" extra sent via FCM. http(s) links go to the browser,
   * simorgh:// links become intent data for the nav graph, and anything else is
   * ignored instead of being injected into intent.data with an arbitrary scheme.
   * A device with no browser must not crash the app when a push is tapped.
   */
  private fun handleDeeplinkExtra(intent: Intent) {
    // VIEW deeplink (simorgh://...) arriving as intent data, first launch or
    // onNewIntent alike.
    intent.data?.takeIf { it.scheme?.lowercase() == "simorgh" }?.let {
      _pendingDeeplink.value = it
    }
    // Trim like every other pasted/model-supplied URL in the app: a push
    // payload value copied with a surrounding space or newline failed the
    // startsWith checks below and the tap silently went nowhere.
    val link = intent.getStringExtra("deeplink")?.trim()?.takeIf { it.isNotEmpty() } ?: return
    Log.d(TAG, "Found deeplink extra: $link")
    when {
      link.startsWith("http://") || link.startsWith("https://") -> {
        try {
          startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
        } catch (e: android.content.ActivityNotFoundException) {
          Log.e(TAG, "No browser available to open deeplink", e)
        }
      }
      link.startsWith("simorgh://") -> _pendingDeeplink.value = link.toUri()
      else -> Log.w(TAG, "Ignoring deeplink with unsupported scheme: $link")
    }
  }

  override fun onResume() {
    super.onResume()

    firebaseAnalytics?.logEvent(
      FirebaseAnalytics.Event.APP_OPEN,
      bundleOf(
        "app_version" to BuildConfig.VERSION_NAME,
        "os_version" to Build.VERSION.SDK_INT.toString(),
        "device_model" to Build.MODEL,
      ),
    )
  }

  companion object {
    private const val TAG = "AGMainActivity"
  }
}


