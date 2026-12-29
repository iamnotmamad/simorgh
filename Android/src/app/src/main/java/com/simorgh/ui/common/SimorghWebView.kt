package com.simorgh.ui.common

import android.Manifest
import android.content.Context
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import java.io.File

private const val TAG = "AGSimorghWebView"

/**
 * A WebView [PermissionRequest] waiting on the Android runtime-permission
 * dialogs. A request must be resolved exactly once, with grant() of the
 * allowed subset or deny(): granting camera and audio in two separate
 * grant() calls, or never resolving after the user denies the Android
 * permission, leaves the page's getUserMedia() promise pending forever.
 */
private class PendingWebPermissionRequest(
  val request: PermissionRequest,
  val wantsCamera: Boolean,
  val wantsAudio: Boolean,
) {
  var cameraGranted: Boolean? = null
  var audioGranted: Boolean? = null
}
private val iframeWrapper =
  """
  <html>
    <body style="margin:0;padding:0;">
      <iframe
          width="100%"
          height="100%"
          src="___"
          frameborder="0"
          style="border:0;">
      </iframe>
    </body>
  </html>
  """
    .trimIndent()

/**
 * A base [WebViewClient] for [SimorghWebView] that handles local asset loading and logs page
 * finishing.
 */
open class BaseSimorghWebViewClient(private val context: Context) : WebViewClient() {
  private val localFileAssetsLoader =
    WebViewAssetLoader.Builder()
      .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
      .addPathHandler("/", WebViewAssetLoader.InternalStoragePathHandler(context, context.filesDir))
      .build()

  override fun shouldInterceptRequest(
    view: WebView?,
    request: WebResourceRequest?,
  ): WebResourceResponse? {
    val url = request?.url
    // Match the exact local origin, not a string prefix (a host like
    // appassets.androidplatform.net.evil.com must not be treated as local).
    if (url != null && url.scheme == "https" && url.host == "appassets.androidplatform.net") {
      val path = url.path ?: ""
      if (!path.startsWith("/assets/")) {
        // Only imported-skill files may be served from internal storage. The asset
        // loader is rooted at filesDir, which also holds the DataStore files
        // (datastore/user_data.pb contains secrets and access tokens), so serving
        // arbitrary paths would let skill JavaScript read them. Built-in skills
        // are served from /assets/ above.
        val skillsDir = File(context.filesDir, "skills").canonicalFile
        val localFile = File(context.filesDir, path).canonicalFile
        val insideSkillsDir =
          localFile.path == skillsDir.path ||
            localFile.path.startsWith(skillsDir.path + File.separator)
        // Returns 404 if file does not exist or is outside the skills directory.
        if (!insideSkillsDir || !localFile.exists() || localFile.isDirectory) {
          return WebResourceResponse("text/plain", "UTF-8", null)
        }
      }
      return localFileAssetsLoader.shouldInterceptRequest(url)
    }
    return super.shouldInterceptRequest(view, request)
  }
}

/**
 * A reusable Composable that wraps an Android WebView, providing common configurations and handling
 * for permissions, local asset loading, and JavaScript interfaces.
 */
@Composable
fun SimorghWebView(
  modifier: Modifier = Modifier,
  initialUrl: String? = null,
  useIframeWrapper: Boolean = false,
  preventParentScrolling: Boolean = false,
  allowRequestPermission: Boolean = false,
  onWebViewCreated: ((WebView) -> Unit)? = null,
  onConsoleMessage: ((ConsoleMessage?) -> Unit)? = null,
  onPermissionRequest: ((PermissionRequest?) -> Unit)? = null,
  customWebViewClient: WebViewClient? = null,
) {
  val context = LocalContext.current

  val curWebViewClient = remember {
    customWebViewClient ?: BaseSimorghWebViewClient(context = context)
  }
  var pendingPermissionRequest by remember { mutableStateOf<PendingWebPermissionRequest?>(null) }

  // The AndroidView factory runs once per composition slot, and chat
  // messages are composed by position without keys: loading a history
  // session (or switching models) can put a different webview message in
  // the same slot, and the factory-captured initialUrl/callbacks then
  // kept showing the previous message's page and reporting to the
  // previous model. Track what was actually loaded so update can reload
  // on a real change, and read the callbacks through updated state.
  val loadedInitialUrl =
    remember { java.util.concurrent.atomic.AtomicReference<Pair<String, Boolean>?>(null) }
  val currentAllowRequestPermission by rememberUpdatedState(allowRequestPermission)
  val currentOnConsoleMessage by rememberUpdatedState(onConsoleMessage)
  val currentOnPermissionRequest by rememberUpdatedState(onPermissionRequest)

  fun loadInitialUrl(webView: WebView, url: String, useIframeWrapper: Boolean) {
    if (useIframeWrapper) {
      // The URL comes from skill output and is interpolated into an
      // HTML attribute: an unescaped quote breaks out of src="..." and
      // injects arbitrary markup/script into the wrapper page itself.
      // That script runs in the top frame, where getUserMedia reaches
      // the permission prompt -- the embedded page alone cannot, as
      // the iframe carries no allow="camera; microphone". Escape the
      // attribute value so the URL stays a URL.
      val escapedUrl =
        url
          .replace("&", "&amp;")
          .replace("\"", "&quot;")
          .replace("<", "&lt;")
          .replace(">", "&gt;")
      webView.loadDataWithBaseURL(
        null,
        iframeWrapper.replace("___", escapedUrl),
        "text/html",
        "UTF-8",
        null,
      )
    } else {
      webView.loadUrl(url)
    }
  }

  // Resolve once both decisions are in: grant only the resources the user
  // actually allowed (anything else the page asked for, e.g.
  // RESOURCE_PROTECTED_MEDIA_ID or MIDI sysex, is never auto-granted), and
  // deny when nothing was allowed so getUserMedia() rejects instead of
  // hanging forever.
  fun resolvePermissionRequestIfDecided() {
    val pending = pendingPermissionRequest ?: return
    if (
      (pending.wantsCamera && pending.cameraGranted == null) ||
        (pending.wantsAudio && pending.audioGranted == null)
    ) {
      return
    }
    pendingPermissionRequest = null
    val allowed = buildList {
      if (pending.cameraGranted == true) add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
      if (pending.audioGranted == true) add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
    }
    if (allowed.isEmpty()) {
      pending.request.deny()
    } else {
      pending.request.grant(allowed.toTypedArray())
    }
  }

  val audioPermissionLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission()) {
      isGranted: Boolean ->
      pendingPermissionRequest?.audioGranted = isGranted
      resolvePermissionRequestIfDecided()
    }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission()) {
      isGranted: Boolean ->
      val pending = pendingPermissionRequest
      pending?.cameraGranted = isGranted
      // Ask for audio only after the camera dialog finishes: launching both
      // runtime-permission dialogs at once can drop one of them.
      if (pending != null && pending.wantsAudio && pending.audioGranted == null) {
        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
      } else {
        resolvePermissionRequestIfDecided()
      }
    }

  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      WebView(ctx).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )

        settings.apply {
          javaScriptEnabled = true
          domStorageEnabled = true
          allowFileAccess = true
          mediaPlaybackRequiresUserGesture = false
        }

        if (preventParentScrolling) {
          setOnTouchListener { v, event ->
            v.parent.requestDisallowInterceptTouchEvent(true)
            false
          }
        }

        webChromeClient =
          object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
              Log.d(
                TAG,
                "${consoleMessage?.message()} -- From line ${consoleMessage?.lineNumber()} of ${consoleMessage?.sourceId()}",
              )
              currentOnConsoleMessage?.invoke(consoleMessage)
              return super.onConsoleMessage(consoleMessage)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
              if (!currentAllowRequestPermission) {
                request?.deny()
                return
              }

              if (request == null) return
              currentOnPermissionRequest?.invoke(request)
                ?: run {
                  val resources = request.resources
                  val isCameraRequest = resources.any {
                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                  }
                  val isAudioRequest = resources.any {
                    it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                  }

                  // Only camera/microphone go through the Android permission
                  // dialogs. A request for anything else (protected media
                  // id, MIDI sysex, ...) is denied instead of auto-granted,
                  // and a second request while one is already waiting on a
                  // dialog is denied instead of clobbering the pending one
                  // (which left the first request unresolved forever).
                  if ((!isCameraRequest && !isAudioRequest) || pendingPermissionRequest != null) {
                    request.deny()
                    return@run
                  }

                  pendingPermissionRequest =
                    PendingWebPermissionRequest(
                      request = request,
                      wantsCamera = isCameraRequest,
                      wantsAudio = isAudioRequest,
                    )
                  if (isCameraRequest) {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                  } else {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                }
            }
          }

        webViewClient = curWebViewClient

        initialUrl?.let { url ->
          loadedInitialUrl.set(url to useIframeWrapper)
          loadInitialUrl(webView = this, url = url, useIframeWrapper = useIframeWrapper)
        }
        onWebViewCreated?.invoke(this)
      }
    },
    update = { webView ->
      // Reload only when the slot now represents a different page. A null
      // initialUrl (the agent skill WebView, driven externally) must not
      // unload whatever it is currently running.
      val url = initialUrl
      if (url != null && loadedInitialUrl.get() != (url to useIframeWrapper)) {
        // A permission request still waiting on a dialog belongs to the
        // page being replaced; deny it so its grant cannot land on the
        // new page and its slot cannot block the new page's request.
        pendingPermissionRequest?.request?.deny()
        pendingPermissionRequest = null
        loadedInitialUrl.set(url to useIframeWrapper)
        loadInitialUrl(webView = webView, url = url, useIframeWrapper = useIframeWrapper)
      }
    },
    onRelease = { webView ->
      // Never leave a permission request unresolved when the view goes away.
      pendingPermissionRequest?.request?.deny()
      pendingPermissionRequest = null
      webView.stopLoading()
      webView.destroy()
    },
  )
}



