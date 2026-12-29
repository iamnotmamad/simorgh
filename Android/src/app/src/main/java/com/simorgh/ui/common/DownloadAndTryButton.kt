package com.simorgh.ui.common

import android.content.Intent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.RuntimeType
import com.simorgh.data.Task
import com.simorgh.ui.common.tos.GemmaTermsOfUseDialog
import com.simorgh.ui.common.tos.TosViewModel
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.modelmanager.TokenRequestResultType
import com.simorgh.ui.modelmanager.TokenStatus
import java.net.HttpURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import java.util.Locale

private const val TAG = "AGDownloadAndTryButton"
private const val SYSTEM_RESERVED_MEMORY_IN_BYTES = 3 * (1L shl 30)


/**
 * Handles the "Download & Try it" button click, managing the model download process based on
 * various conditions.
 *
 * If the button is enabled and not currently checking the token, it initiates a coroutine to handle
 * the download logic.
 *
 * For models requiring download first, it specifically addresses HuggingFace URLs by first checking
 * if authentication is necessary. If no authentication is needed, the download starts directly.
 * Otherwise, it checks the current token status; if the token is invalid or expired, a token
 * exchange flow is initiated. If a valid token exists, it attempts to access the download URL. If
 * access is granted, the download begins; if not, a new token is requested.
 *
 * For non-HuggingFace URLs that need downloading, the download starts directly.
 *
 * If the model doesn't need to be downloaded first, the provided `onClicked` callback is executed.
 *
 * Additionally, for gated HuggingFace models, if accessing the model after token exchange results
 * in a forbidden error, a modal bottom sheet is displayed, prompting the user to acknowledge the
 * user agreement by opening it in a custom tab. Upon closing the tab, the download process is
 * retried.
 *
 * The composable also manages UI states for indicating token checking and displaying the agreement
 * acknowledgement sheet, and it handles requesting notification permissions before initiating the
 * actual download.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadAndTryButton(
  task: Task?,
  model: Model,
  enabled: Boolean,
  downloadStatus: ModelDownloadStatusType?,
  downloadProgress: Float,
  modelManagerViewModel: ModelManagerViewModel,
  onClicked: () -> Unit,
  modifier: Modifier = Modifier,
  tosViewModel: TosViewModel = hiltViewModel(),
  modifierWhenExpanded: Modifier = Modifier,
  compact: Boolean = false,
  canShowTryIt: Boolean = true,
  downloadButtonBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  // Keyed by model name: in the chat panel the same composable slot is reused
  // when switching models, and unkeyed state leaked the previous model's
  // progress row (and its cancel action) onto the next model.
  var checkingToken by remember(model.name) { mutableStateOf(false) }
  var showAgreementAckSheet by remember(model.name) { mutableStateOf(false) }
  var showErrorDialog by remember(model.name) { mutableStateOf(false) }
  var showMemoryWarning by remember(model.name) { mutableStateOf(false) }
  var showGemmaTos by remember(model.name) { mutableStateOf(false) }
  var downloadStarted by remember(model.name) { mutableStateOf(false) }
  // The chat panel reuses this slot when the user switches models, and the
  // download flow is async (URL probes, OAuth, agreement tab, permission
  // dialog). rememberLauncherForActivityResult callbacks always see the
  // latest composition, so a flow started for model A could finish after a
  // switch to B and download B -- a model the user never asked for, without
  // the access token that was set on A. Track which model is current now,
  // and remember the exact target each external flow was launched for.
  val currentModelName by rememberUpdatedState(model.name)
  var pendingPermissionDownload by remember { mutableStateOf<Pair<Task?, Model>?>(null) }
  var pendingExternalFlowTarget by remember { mutableStateOf<Pair<Task?, Model>?>(null) }
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val sheetState = rememberModalBottomSheetState()

  // PARTIALLY_DOWNLOADED also needs the download (resume) action; without it
  // the row showed a progress bar with only a stop button and no way to
  // resume after a failed auto-resume.
  val needToDownloadFirst =
    (downloadStatus == ModelDownloadStatusType.NOT_DOWNLOADED ||
      downloadStatus == ModelDownloadStatusType.FAILED ||
      downloadStatus == ModelDownloadStatusType.PARTIALLY_DOWNLOADED) &&
      model.localFileRelativeDirPathOverride.isEmpty() &&
      model.runtimeType != RuntimeType.AICORE
  // A failed/cancelled download must bring the download button back; without
  // this the row stayed on the progress bar forever and the only action was
  // the X button, which deletes the model and hides the error.
  LaunchedEffect(downloadStatus) {
    if (
      downloadStatus == ModelDownloadStatusType.FAILED ||
        downloadStatus == ModelDownloadStatusType.NOT_DOWNLOADED ||
        downloadStatus == ModelDownloadStatusType.SUCCEEDED
    ) {
      downloadStarted = false
      checkingToken = false
    }
  }
  val inProgress = downloadStatus == ModelDownloadStatusType.IN_PROGRESS
  val downloadSucceeded = downloadStatus == ModelDownloadStatusType.SUCCEEDED
  val isPartiallyDownloaded = downloadStatus == ModelDownloadStatusType.PARTIALLY_DOWNLOADED
  val showDownloadProgress =
    !downloadSucceeded && (downloadStarted || checkingToken || inProgress)

  // A launcher for requesting notification permission.
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      // Download the model the permission was requested for, not whatever
      // model this slot shows by the time the result arrives.
      val pending = pendingPermissionDownload
      pendingPermissionDownload = null
      if (pending != null) {
        modelManagerViewModel.downloadModel(task = pending.first, model = pending.second)
      }
    }

  // Function to kick off download.
  val startDownload: (String?, Task?, Model) -> Unit = { accessToken, targetTask, targetModel ->
    if (targetModel.name != currentModelName) {
      // The user switched models while this flow was probing/authenticating;
      // starting the download now would act on a model they moved away from
      // (and, via the permission launcher, could download the new model).
      checkingToken = false
      downloadStarted = false
    } else {
      targetModel.accessToken = accessToken
      pendingPermissionDownload = targetTask to targetModel
      checkNotificationPermissionAndStartDownload(
        context = context,
        launcher = permissionLauncher,
        modelManagerViewModel = modelManagerViewModel,
        task = targetTask,
        model = targetModel,
      )
      checkingToken = false
    }
  }

  // A launcher for opening the custom tabs intent for requesting user agreement ack.
  // Once the tab is closed, try starting the download process.
  val agreementAckLauncher: ActivityResultLauncher<Intent> =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
      Log.d(TAG, "User closes the browser tab. Re-check access before downloading.")
      val target = pendingExternalFlowTarget
      pendingExternalFlowTarget = null
      if (target == null) return@rememberLauncherForActivityResult
      // Closing the tab does not prove the terms were accepted; probe again
      // instead of starting a download that dies with 403 in the worker.
      scope.launch(Dispatchers.IO) {
        val probeCode =
          modelManagerViewModel.getModelUrlResponse(
            model = target.second,
            accessToken = modelManagerViewModel.curAccessToken,
          )
        withContext(Dispatchers.Main) {
          if (probeCode == HttpURLConnection.HTTP_OK) {
            startDownload(modelManagerViewModel.curAccessToken, target.first, target.second)
          } else if (target.second.name != currentModelName) {
            checkingToken = false
            downloadStarted = false
          } else {
            checkingToken = false
            downloadStarted = false
            if (probeCode == HttpURLConnection.HTTP_FORBIDDEN) {
              showAgreementAckSheet = true
            } else {
              showErrorDialog = true
            }
          }
        }
      }
    }

  // A launcher for handling the authentication flow.
  // It processes the result of the authentication activity and then checks if a user agreement
  // acknowledgement is needed before proceeding with the model download.
  val authResultLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
      val target = pendingExternalFlowTarget
      pendingExternalFlowTarget = null
      if (target == null) return@rememberLauncherForActivityResult
      modelManagerViewModel.handleAuthResult(
        result,
        onTokenRequested = { tokenRequestResult ->
          when (tokenRequestResult.status) {
            TokenRequestResultType.SUCCEEDED -> {
              Log.d(TAG, "Token request succeeded. Checking if we need user to ack user agreement")
              scope.launch(Dispatchers.IO) {
                // Check if we can use the current token to access model. If not, we might need to
                // acknowledge the user agreement.
                val probeCode =
                  modelManagerViewModel.getModelUrlResponse(
                    model = target.second,
                    accessToken = modelManagerViewModel.curAccessToken,
                  )
                if (probeCode == HttpURLConnection.HTTP_FORBIDDEN) {
                  Log.d(TAG, "Model '${target.second.name}' needs user agreement ack.")
                  if (target.second.name == currentModelName) {
                    showAgreementAckSheet = true
                  } else {
                    checkingToken = false
                    downloadStarted = false
                  }
                } else if (probeCode == HttpURLConnection.HTTP_OK) {
                  Log.d(
                    TAG,
                    "Model '${target.second.name}' does NOT need user agreement ack. Start downloading...",
                  )
                  withContext(Dispatchers.Main) {
                    startDownload(modelManagerViewModel.curAccessToken, target.first, target.second)
                  }
                } else {
                  // 404/429/5xx/network: starting the worker would only fail.
                  checkingToken = false
                  downloadStarted = false
                  Log.e(TAG, "Model url probe after auth failed with code $probeCode")
                  if (target.second.name == currentModelName) {
                    showErrorDialog = true
                  }
                }
              }
            }

            TokenRequestResultType.FAILED -> {
              Log.d(
                TAG,
                "Token request done. Error message: ${tokenRequestResult.errorMessage ?: ""}",
              )
              checkingToken = false
              downloadStarted = false
            }

            TokenRequestResultType.USER_CANCELLED -> {
              Log.d(TAG, "User cancelled. Do nothing")
              checkingToken = false
              downloadStarted = false
            }
          }
        },
      )
    }

  // Function to kick off the authentication and token exchange flow.
  val startTokenExchange = {
    if (model.name != currentModelName) {
      // Switched models while probing; do not pop an OAuth flow for the
      // model the user already moved away from.
      checkingToken = false
      downloadStarted = false
    } else {
      pendingExternalFlowTarget = task to model
      val authRequest = modelManagerViewModel.getAuthorizationRequest()
      val authIntent = modelManagerViewModel.authService.getAuthorizationRequestIntent(authRequest)
      authResultLauncher.launch(authIntent)
    }
  }

  // Launches a coroutine to handle the initial check and potential authentication flow
  // before downloading the model. It checks if the model needs to be downloaded first,
  // handles HuggingFace URLs by verifying the need for authentication, and initiates
  // the token exchange process if required or proceeds with the download if no auth is needed
  // or a valid token is available.
  val handleClickButton = {
    scope.launch(Dispatchers.IO) {
      if (needToDownloadFirst) {
        downloadStarted = true
        // For HuggingFace urls
        if (com.simorgh.data.isHuggingFaceUrl(model.url)) {
          checkingToken = true

          // Check if the url needs auth.
          Log.d(
            TAG,
            "Model '${model.name}' is from HuggingFace. Checking if the url needs auth to download",
          )
          val firstResponseCode = modelManagerViewModel.getModelUrlResponse(model = model)
          if (firstResponseCode == HttpURLConnection.HTTP_OK) {
            Log.d(TAG, "Model '${model.name}' doesn't need auth. Start downloading the model...")
            withContext(Dispatchers.Main) { startDownload(null, task, model) }
            return@launch
          } else if (
            firstResponseCode != HttpURLConnection.HTTP_UNAUTHORIZED &&
              firstResponseCode != HttpURLConnection.HTTP_FORBIDDEN
          ) {
            // 404 (model removed/renamed), 429, 5xx and network errors are
            // not an auth problem; sending the user through OAuth for them
            // only loops back to the same failure.
            checkingToken = false
            downloadStarted = false
            Log.e(TAG, "Model url probe failed with code $firstResponseCode")
            if (model.name == currentModelName) {
              showErrorDialog = true
            }
            return@launch
          }
          Log.d(TAG, "Model '${model.name}' needs auth. Start token exchange process...")

          // Get current token status
          val tokenStatusAndData = modelManagerViewModel.getTokenStatusAndData()

          when (tokenStatusAndData.status) {
            // If token is not stored or expired, log in and request a new token.
            TokenStatus.NOT_STORED,
            TokenStatus.EXPIRED -> {
              withContext(Dispatchers.Main) { startTokenExchange() }
            }

            // If token is still valid...
            TokenStatus.NOT_EXPIRED -> {
              // Use the current token to check the download url.
              Log.d(TAG, "Checking the download url '${model.url}' with the current token...")
              val responseCode =
                modelManagerViewModel.getModelUrlResponse(
                  model = model,
                  accessToken = tokenStatusAndData.data!!.accessToken,
                )
              if (responseCode == HttpURLConnection.HTTP_OK) {
                // Download url is accessible. Download the model.
                Log.d(TAG, "Download url is accessible with the current token.")

                withContext(Dispatchers.Main) {
                  startDownload(tokenStatusAndData.data!!.accessToken, task, model)
                }
              }
              // Valid token but forbidden: the gated model's terms have not
              // been accepted yet. Re-running OAuth cannot fix that.
              else if (responseCode == HttpURLConnection.HTTP_FORBIDDEN) {
                Log.d(TAG, "Model '${model.name}' needs user agreement ack.")
                modelManagerViewModel.curAccessToken = tokenStatusAndData.data!!.accessToken
                if (model.name == currentModelName) {
                  showAgreementAckSheet = true
                } else {
                  checkingToken = false
                  downloadStarted = false
                }
              } else {
                checkingToken = false
                downloadStarted = false
                Log.e(TAG, "Model url probe with token failed with code $responseCode")
                if (model.name == currentModelName) {
                  showErrorDialog = true
                }
              }
            }
          }
        }
        // For other urls, just download the model.
        else {
          Log.d(
            TAG,
            "Model '${model.name}' is not from huggingface. Start downloading the model...",
          )
          withContext(Dispatchers.Main) { startDownload(null, task, model) }
        }
      }
      // No need to download. Directly open the model.
      else {
        withContext(Dispatchers.Main) {
          // A model switch between the tap and this IO hop must not open
          // the previous model.
          if (model.name == currentModelName) {
            onClicked()
          }
        }
      }
    }
  }

  val checkMemoryAndClickDownloadButton = {
    // Gemma models are governed by the Gemma Terms of Use; the dialog and its
    // persisted acceptance existed but were never wired into the download
    // flow, so Gemma models downloaded without any acceptance.
    if (
      needToDownloadFirst &&
        model.name.contains("gemma", ignoreCase = true) &&
        !tosViewModel.getIsGemmaTermsOfUseAccepted()
    ) {
      showGemmaTos = true
    } else if (isMemoryLow(context = context, model = model) &&
        !modelManagerUiState.acknowledgedRamWarningModels.contains(model.name)) {
      showMemoryWarning = true
    } else {
      handleClickButton()
    }
  }

  if (!showDownloadProgress) {
    var buttonModifier: Modifier = modifier.height(42.dp)
    if (!compact) {
      buttonModifier = buttonModifier.then(modifierWhenExpanded)
    }
    Button(
      modifier = buttonModifier.shadow(if (enabled) 8.dp else 0.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black),
      shape = CircleShape,
      border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
      colors =
        ButtonDefaults.buttonColors(
          containerColor =
            if (
              (!downloadSucceeded || !canShowTryIt) &&
                model.localFileRelativeDirPathOverride.isEmpty()
            ) {
              downloadButtonBackgroundColor
            } else if (task != null) {
              getTaskBgGradientColors(task = task)[1]
            } else {
              MaterialTheme.colorScheme.primary
            }
        ),
      contentPadding = PaddingValues(horizontal = 12.dp),
      onClick = {
        if (!enabled || checkingToken) {
          return@Button
        }

        checkMemoryAndClickDownloadButton()
      },
    ) {
      val textColor =
        if (!enabled) {
          // Define the color for disabled button.
          MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        } else if (!downloadSucceeded && model.localFileRelativeDirPathOverride.isEmpty()) {
          MaterialTheme.colorScheme.onSurface
        } else if (task != null) {
          Color.White
        } else {
          MaterialTheme.colorScheme.onPrimary
        }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          if (needToDownloadFirst) {
            Icons.Outlined.FileDownload
          } else {
            Icons.AutoMirrored.Rounded.ArrowForward
          },
          contentDescription = null,
          tint = textColor,
        )

        if (!compact) {
          if (needToDownloadFirst) {
            Text(
              stringResource(R.string.download),
              color = textColor,
              style = MaterialTheme.typography.titleMedium,
            )
          } else if (canShowTryIt) {
            Text(
              stringResource(R.string.try_it),
              color = textColor,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              autoSize =
                TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 16.sp, stepSize = 1.sp),
            )
          }
        }
      }
    }
  }
  // Download progress.
  else {
    val animatedProgress = remember { Animatable(0f) }

    var downloadProgressModifier: Modifier = modifier
    if (!compact) {
      downloadProgressModifier = downloadProgressModifier.fillMaxWidth()
    }
    downloadProgressModifier =
      downloadProgressModifier
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .padding(horizontal = 8.dp)
        .height(42.dp)
    Row(modifier = downloadProgressModifier, verticalAlignment = Alignment.CenterVertically) {
      if (checkingToken) {
        Text(
          stringResource(R.string.checking_access),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = if (!compact) Modifier.fillMaxWidth().padding(horizontal = 12.dp) else Modifier.padding(horizontal = 4.dp),
        )
      } else {
        Text(
          String.format(Locale.US, "%d%%", (downloadProgress.coerceIn(0f, 1f) * 100).toInt()),
          style =
            MaterialTheme.typography.bodyMedium.copy(
              // This stops numbers from "jumping around" when being updated.
              fontFeatureSettings = "tnum"
            ),
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(start = 12.dp).width(if (compact) 32.dp else 44.dp),
        )
        if (!compact) {
          val color =
            if (task != null) getTaskBgGradientColors(task = task)[1]
            else MaterialTheme.colorScheme.primary
          LinearProgressIndicator(
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            progress = { animatedProgress.value },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          )
        }
        val cbStop = stringResource(R.string.cd_stop_icon)
        IconButton(
          onClick = {
            downloadStarted = false
            modelManagerViewModel.cancelDownloadModel(model = model)
          },
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
          modifier = Modifier.semantics { contentDescription = cbStop },
        ) {
          Icon(
            Icons.Outlined.Close,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
    LaunchedEffect(downloadProgress) {
      animatedProgress.animateTo(downloadProgress, animationSpec = tween(150))
    }
  }

  // A ModalBottomSheet composable that displays information about the user agreement
  // for a gated model and provides a button to open the agreement in a custom tab.
  // Upon clicking the button, it constructs the agreement URL, launches it using a
  // custom tab, and then dismisses the bottom sheet.
  if (showAgreementAckSheet) {
    ModalBottomSheet(
      onDismissRequest = {
        showAgreementAckSheet = false
        checkingToken = false
        downloadStarted = false
      },
      sheetState = sheetState,
      modifier = Modifier.wrapContentHeight(),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 16.dp),
      ) {
        Text("Acknowledge user agreement", style = MaterialTheme.typography.titleLarge)
        Text(
          "This is a gated model. Please click the button below to view and agree to the user agreement. After accepting, simply close that tab to proceed with the model download.",
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(vertical = 16.dp),
        )
        Button(
          onClick = {
            // Get agreement url from model url.
            val index = model.url.indexOf("/resolve/")
            // Show it in a tab.
            if (index >= 0) {
              val agreementUrl = model.url.substring(0, index)

              val customTabsIntent = CustomTabsIntent.Builder().build()
              customTabsIntent.intent.setData(agreementUrl.toUri())
              pendingExternalFlowTarget = task to model
              agreementAckLauncher.launch(customTabsIntent.intent)
            } else {
              // No agreement page to open; do not leave the row stuck in
              // "checking access" with no cancel button.
              checkingToken = false
              downloadStarted = false
              showErrorDialog = true
            }
            // Dismiss the sheet.
            showAgreementAckSheet = false
          }
        ) {
          Text("Open user agreement")
        }
      }
    }
  }

  if (showErrorDialog) {
    AlertDialog(
      icon = {
        Icon(
          Icons.Rounded.Error,
          contentDescription = stringResource(R.string.cd_error),
          tint = MaterialTheme.colorScheme.error,
        )
      },
      title = { Text(stringResource(R.string.unknown_network_error)) },
      text = { Text(stringResource(R.string.check_internet_connection)) },
      onDismissRequest = { showErrorDialog = false },
      confirmButton = { TextButton(onClick = { showErrorDialog = false }) { Text(stringResource(R.string.close)) } },
    )
  }

  if (showGemmaTos) {
    GemmaTermsOfUseDialog(
      onTosAccepted = {
        tosViewModel.acceptGemmaTermsOfUse()
        showGemmaTos = false
        checkMemoryAndClickDownloadButton()
      },
      onCancel = { showGemmaTos = false },
    )
  }

  if (showMemoryWarning) {
    MemoryWarningAlert(
      onProceeded = {
        modelManagerViewModel.acknowledgeRamWarning(model.name)
        handleClickButton()
        showMemoryWarning = false
      },
      onDismissed = { showMemoryWarning = false },
    )
  }
}


