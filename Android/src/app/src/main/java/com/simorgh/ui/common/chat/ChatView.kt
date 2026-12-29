package com.simorgh.ui.common.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.simorgh.SimorghEvent
import com.simorgh.R
import com.simorgh.data.Model
import com.simorgh.data.ModelDownloadStatusType
import com.simorgh.data.Task
import com.simorgh.firebaseAnalytics
import com.simorgh.ui.common.ModelPageAppBar
import com.simorgh.ui.common.copyBitmapToClipboard
import com.simorgh.ui.common.saveBitmapToMediaStore
import com.simorgh.ui.common.shareBitmap
import com.simorgh.ui.modelmanager.ModelInitializationStatusType
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Explicit import to avoid ambiguity with proto ChatSide
import com.simorgh.ui.common.chat.ChatSide

private const val TAG = "AGChatView"

data class SendMessageTrigger(val model: Model, val messages: List<ChatMessage>)


/**
 * A composable that displays a chat interface, allowing users to interact with different models
 * associated with a given task.
 */
@Composable
fun ChatView(
  task: Task,
  viewModel: ChatViewModel,
  modelManagerViewModel: ModelManagerViewModel,
  onSendMessage: (Model, List<ChatMessage>) -> Unit,
  onRunAgainClicked: (Model, ChatMessage) -> Unit,
  onBenchmarkClicked: (Model, ChatMessage, Int, Int) -> Unit,
  navigateUp: () -> Unit,
  modifier: Modifier = Modifier,
  skillCount: Int = 0,
  mcpCount: Int = 0,
  onResetSessionClicked:
    (
      model: Model, initialMessages: List<ChatMessage>, clearHistory: Boolean, onDone: () -> Unit,
    ) -> Unit =
    { _, _, _, onDone ->
      onDone()
    },
  onStreamImageMessage: (Model, ChatMessageImage) -> Unit = { _, _ -> },
  onStopButtonClicked: (Model) -> Unit = {},
  onSkillClicked: () -> Unit = {},
  onMcpClicked: () -> Unit = {},
  showStopButtonInInputWhenInProgress: Boolean = false,
  composableBelowMessageList: @Composable (Model) -> Unit = {},
  showImagePicker: Boolean = false,
  showAudioPicker: Boolean = false,
  emptyStateComposable: @Composable (Model) -> Unit = {},
  allowEditingSystemPrompt: Boolean = false,
  curSystemPrompt: String = "",
  onSystemPromptChanged: (String) -> Unit = {},
  sendMessageTrigger: SendMessageTrigger? = null,
) {
  val uiState by viewModel.uiState.collectAsState()
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val selectedModel = modelManagerUiState.selectedModel

  // Image viewer related.
  var selectedImageIndex by remember { mutableIntStateOf(-1) }
  var allImageViewerImages by remember { mutableStateOf<List<Bitmap>>(listOf()) }
  var showImageViewer by remember { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }

  // Chat history drawer.
  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val allHistorySessions by viewModel.historySessions.collectAsState()
  val historySessions =
    remember(allHistorySessions, task.id) { allHistorySessions.filter { it.taskId == task.id } }

  val context = LocalContext.current

  val currentMessages = uiState.messagesByModel[selectedModel.name] ?: emptyList()
  LaunchedEffect(uiState.inProgress) {
    if (!uiState.inProgress && currentMessages.isNotEmpty()) {
      viewModel.saveSession(
        sessionId = viewModel.currentSessionId,
        messages = currentMessages,
        originalModel = selectedModel.name,
        taskId = task.id,
        context = context,
      )
    }
  }
  val scope = rememberCoroutineScope()
  var navigatingUp by remember { mutableStateOf(false) }

  // A history load deserializes on IO (image/audio files) and only then
  // replaces the messages and currentSessionId. Nothing identified which
  // load was still wanted, so a slower earlier load landing after a newer
  // load, a new-chat, a clear-all or a delete silently won: the wrong
  // session opened, or a just-deleted session came back and the next save
  // resurrected it in storage. Every history action bumps the generation;
  // a load applies only if its generation is still current (and the model
  // it was started for is still selected). historyLoadInFlight tracks
  // whether the resetting flag is owned by a load, so a superseding action
  // that runs no reset of its own (deleting another session) can clear it
  // instead of leaving sending disabled forever, while a stale load never
  // clears a newer load's/reset's flag. All of this runs on the main
  // thread (clicks and the load coroutine's resumption).
  var historyLoadGeneration by remember { mutableIntStateOf(0) }
  var historyLoadInFlight by remember { mutableStateOf(false) }

  val handleNavigateUp = {
    navigatingUp = true
    navigateUp()

    // clean up all models.
    scope.launch(Dispatchers.Default) {
      for (model in task.models) {
        modelManagerViewModel.cleanupModel(context = context, task = task, model = model)
      }
    }
  }

  // Initialize model when model/download state changes.
  val curDownloadStatus = modelManagerUiState.modelDownloadStatus[selectedModel.name]
  LaunchedEffect(curDownloadStatus, selectedModel.name) {
    if (!navigatingUp) {
      if (curDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED) {
        Log.d(TAG, "Initializing model '${selectedModel.name}' from ChatView launched effect")
        modelManagerViewModel.initializeModel(context, task = task, model = selectedModel)
      }
    }
  }

  LaunchedEffect(sendMessageTrigger) {
    sendMessageTrigger?.let { trigger -> onSendMessage(trigger.model, trigger.messages) }
  }

  // Handle system's edge swipe.
  BackHandler {
    val modelInitializationStatus =
      modelManagerUiState.modelInitializationStatus[selectedModel.name]
    val isModelInitializing =
      modelInitializationStatus?.status == ModelInitializationStatusType.INITIALIZING
    if (drawerState.isOpen) {
      scope.launch { drawerState.close() }
    } else if (!isModelInitializing && !uiState.inProgress) {
      handleNavigateUp()
    }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
        ChatHistorySideSheetContent(
          history = historySessions,
          onHistoryItemClicked = { sessionId ->
            val session = historySessions.firstOrNull { it.sessionId == sessionId }
            if (session != null) {
              Log.d(
                TAG,
                "Analytics: chat_history, action=load_past_chat, capability_name=${task.id}, model_id=${selectedModel.name}, model_version=${selectedModel.version}",
              )
              firebaseAnalytics?.logEvent(
                SimorghEvent.CHAT_HISTORY.id,
                Bundle().apply {
                  putString("action", "load_past_chat")
                  putString("capability_name", task.id)
                  putString("model_id", selectedModel.name)
                  putString("model_version", selectedModel.version)
                },
              )

              val loadGeneration = ++historyLoadGeneration
              historyLoadInFlight = true
              scope.launch {
                viewModel.setIsResettingSession(true)
                val messages =
                  withContext(Dispatchers.IO) { deserializeProtoMessages(session.messagesList) }
                if (loadGeneration != historyLoadGeneration) {
                  // Superseded while deserializing; the newer action owns
                  // the messages, the session id and the resetting flag.
                  return@launch
                }
                historyLoadInFlight = false
                if (
                  modelManagerViewModel.uiState.value.selectedModel.name != selectedModel.name
                ) {
                  // The user switched models mid-load. Applying would put
                  // this session's messages under the old model while
                  // currentSessionId points at it, so the next save of the
                  // new model's chat would overwrite this stored session.
                  viewModel.setIsResettingSession(false)
                  return@launch
                }
                viewModel.clearAllMessages(selectedModel)
                for (msg in messages) {
                  viewModel.addMessage(selectedModel, msg)
                }
                onResetSessionClicked(selectedModel, messages, /* clearHistory= */ false) {
                  viewModel.setIsResettingSession(false)
                }
                viewModel.currentSessionId = session.sessionId
              }
            }
            scope.launch { drawerState.close() }
          },
          onHistoryItemDeleted = { sessionId ->
            historyLoadGeneration++
            if (historyLoadInFlight) {
              historyLoadInFlight = false
              if (sessionId != viewModel.currentSessionId) {
                // No reset runs for deleting another session, so clear the
                // flag the superseded load set. Deleting the current
                // session resets below and owns the flag.
                viewModel.setIsResettingSession(false)
              }
            }
            viewModel.deleteSession(sessionId, context)
            if (sessionId == viewModel.currentSessionId) {
              onResetSessionClicked(selectedModel, emptyList(), /* clearHistory= */ true) {}
              viewModel.currentSessionId = UUID.randomUUID().toString()
            }
          },
          onHistoryItemRenamed = { sessionId, newTitle ->
            viewModel.renameSession(sessionId, newTitle)
          },
          onHistoryItemsDeleteAll = {
            historyLoadGeneration++
            historyLoadInFlight = false
            viewModel.clearAllSessions(context)
            onResetSessionClicked(selectedModel, emptyList(), /* clearHistory= */ true) {}
            viewModel.currentSessionId = UUID.randomUUID().toString()
            scope.launch { drawerState.close() }
          },
          onNewChatClicked = {
            Log.d(
              TAG,
              "Analytics: chat_history, action=click_new_chat, capability_name=${task.id}, model_id=${selectedModel.name}, model_version=${selectedModel.version}",
            )
            firebaseAnalytics?.logEvent(
              SimorghEvent.CHAT_HISTORY.id,
              Bundle().apply {
                putString("action", "click_new_chat")
                putString("capability_name", task.id)
                putString("model_id", selectedModel.name)
                putString("model_version", selectedModel.version)
              },
            )

            historyLoadGeneration++
            historyLoadInFlight = false
            onResetSessionClicked(selectedModel, emptyList(), /* clearHistory= */ true) {}
            viewModel.currentSessionId = UUID.randomUUID().toString()
            scope.launch { drawerState.close() }
          },
          onDismissed = { scope.launch { drawerState.close() } },
        )
      }
    },
    gesturesEnabled = drawerState.isOpen,
  ) {
    Scaffold(
      modifier = modifier,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        ModelPageAppBar(
          task = task,
          model = selectedModel,
          modelManagerViewModel = modelManagerViewModel,
          inProgress = uiState.inProgress,
          modelPreparing = uiState.preparing,
          shouldShowHistoryButton = true,
          onConfigChanged = { old, new ->
            // Filter out config values that are not relevant to the task.
            val filteredOld = old.toMutableMap()
            val filteredNew = new.toMutableMap()
            viewModel.addConfigChangedMessage(
              oldConfigValues = filteredOld,
              newConfigValues = filteredNew,
              model = selectedModel,
            )
          },
          onBackClicked = { handleNavigateUp() },
          onModelSelected = { prevModel, curModel ->
            if (prevModel.name != curModel.name) {
              modelManagerViewModel.cleanupModel(
                context = context,
                task = task,
                model = prevModel,
              )
            }
            modelManagerViewModel.selectModel(model = curModel)
          },
          allowEditingSystemPrompt = allowEditingSystemPrompt,
          curSystemPrompt = curSystemPrompt,
          onSystemPromptChanged = onSystemPromptChanged,
          onHistoryClicked = {
            Log.d(
              TAG,
              "Analytics: chat_history, action=click_history_tab, capability_name=${task.id}, model_id=${selectedModel.name}, model_version=${selectedModel.version}",
            )
            firebaseAnalytics?.logEvent(
              SimorghEvent.CHAT_HISTORY.id,
              Bundle().apply {
                putString("action", "click_history_tab")
                putString("capability_name", task.id)
                putString("model_id", selectedModel.name)
                putString("model_version", selectedModel.version)
              },
            )
            scope.launch { drawerState.open() }
          },
        )
      },
    ) { innerPadding ->
      Box {
        val curModelDownloadStatus = modelManagerUiState.modelDownloadStatus[selectedModel.name]

        composableBelowMessageList(selectedModel)

        Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
          AnimatedContent(
            targetState = curModelDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED
          ) { targetSucceeded ->
            if (targetSucceeded) {
              ChatPanel(
                modelManagerViewModel = modelManagerViewModel,
                task = task,
                selectedModel = selectedModel,
                viewModel = viewModel,
                innerPadding = innerPadding,
                skillCount = skillCount,
                mcpCount = mcpCount,
                navigateUp = navigateUp,
                onSendMessage = { model, messages -> onSendMessage(model, messages) },
                onRunAgainClicked = onRunAgainClicked,
                onBenchmarkClicked = onBenchmarkClicked,
                onStreamImageMessage = onStreamImageMessage,
                onStreamEnd = { averageFps ->
                  viewModel.addMessage(
                    model = selectedModel,
                    message =
                      ChatMessageInfo(
                        content =
                          context.getString(R.string.chat_info_live_camera_ended, averageFps)
                      ),
                  )
                },
                onStopButtonClicked = { onStopButtonClicked(selectedModel) },
                onImageSelected = { bitmaps, selectedBitmapIndex ->
                  selectedImageIndex = selectedBitmapIndex
                  allImageViewerImages = bitmaps
                  showImageViewer = true
                },
                onSkillClicked = onSkillClicked,
                onMcpClicked = onMcpClicked,
                modifier = Modifier.weight(1f),
                showStopButtonInInputWhenInProgress = showStopButtonInInputWhenInProgress,
                showImagePicker = showImagePicker,
                showAudioPicker = showAudioPicker,
                emptyStateComposable = emptyStateComposable,
              )
            } else {
              ModelDownloadStatusInfoPanel(
                model = selectedModel,
                task = task,
                modelManagerViewModel = modelManagerViewModel,
              )
            }
          }
        }

        // Image viewer.
        if (showImageViewer) {
          Dialog(
            onDismissRequest = { showImageViewer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
          ) {
            val dialogSnackbarHostState = remember { SnackbarHostState() }
            val pagerState =
              rememberPagerState(
                pageCount = { allImageViewerImages.size },
                initialPage = selectedImageIndex,
              )
            val scrollEnabled = remember { mutableStateOf(true) }
            Box(modifier = Modifier.fillMaxSize()) {
              HorizontalPager(
                state = pagerState,
                userScrollEnabled = scrollEnabled.value,
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f)),
              ) { page ->
                allImageViewerImages[page].let { image ->
                  ZoomableImage(
                    bitmap = image.asImageBitmap(),
                    pagerState = pagerState,
                    modifier = Modifier.fillMaxSize(),
                  )
                }
              }

              val curBitmap = allImageViewerImages.getOrNull(pagerState.currentPage)

              // Top item: ArrowBack (top left).
              Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                IconButton(onClick = { showImageViewer = false }) {
                  Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.close),
                    tint = Color.White,
                  )
                }
              }

              // Bottom items: Share, Copy, Save.
              val copySuccessMsg = stringResource(R.string.snackbar_copy_to_clipboard_success)
              val copyFailedMsg = stringResource(R.string.snackbar_copy_to_clipboard_failed)
              val saveSuccessMsg = stringResource(R.string.snackbar_save_to_album_success)
              val saveFailedMsg = stringResource(R.string.snackbar_save_to_album_failed)
              Row(
                modifier =
                  Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
              ) {
                // Share button
                IconButton(
                  onClick = {
                    curBitmap?.let { bitmap -> scope.launch { context.shareBitmap(bitmap) } }
                  },
                  modifier = Modifier.size(64.dp),
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                      Icons.Rounded.Share,
                      contentDescription = stringResource(R.string.share),
                      tint = Color.White,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = stringResource(R.string.share),
                      color = Color.White,
                      fontSize = 12.sp,
                      textAlign = TextAlign.Center,
                    )
                  }
                }

                // Copy button
                IconButton(
                  onClick = {
                    curBitmap?.let { bitmap ->
                      scope.launch {
                        val copied = context.copyBitmapToClipboard(bitmap)
                        dialogSnackbarHostState.showSnackbar(if (copied) copySuccessMsg else copyFailedMsg)
                      }
                    }
                  },
                  modifier = Modifier.size(64.dp),
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                      Icons.Rounded.ContentCopy,
                      contentDescription = stringResource(R.string.copy),
                      tint = Color.White,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = stringResource(R.string.copy),
                      color = Color.White,
                      fontSize = 12.sp,
                      textAlign = TextAlign.Center,
                    )
                  }
                }

                // Save button
                IconButton(
                  onClick = {
                    curBitmap?.let { bitmap ->
                      scope.launch {
                        val success =
                          context.saveBitmapToMediaStore(
                            bitmap,
                            "chat_image_${System.currentTimeMillis()}.png",
                          )
                        if (success) {
                          dialogSnackbarHostState.showSnackbar(saveSuccessMsg)
                        } else {
                          dialogSnackbarHostState.showSnackbar(saveFailedMsg)
                        }
                      }
                    }
                  },
                  modifier = Modifier.size(64.dp),
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                      Icons.Rounded.Download,
                      contentDescription = stringResource(R.string.save),
                      tint = Color.White,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = stringResource(R.string.save),
                      color = Color.White,
                      fontSize = 12.sp,
                      textAlign = TextAlign.Center,
                    )
                  }
                }
              }
              SnackbarHost(
                hostState = dialogSnackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Helper function to construct the first message when a session is restored from history.
 */
internal fun buildFirstMessageWithHistory(
  history: List<ChatMessage>,
  originalShortMessage: ChatMessageText,
): ChatMessageText? {
  val prefix =
    history
      .mapNotNull {
        when (it) {
          is ChatMessageText ->
            if (it.side == ChatSide.USER) "User:\n${it.content}" else "Model:\n${it.content}"
          else -> null
        }
      }
      .joinToString("\n\n")

  if (prefix.isEmpty()) {
    return null
  }

  return ChatMessageText(
    content = "$prefix\n\nUser:\n${originalShortMessage.content}",
    side = originalShortMessage.side,
    latencyMs = originalShortMessage.latencyMs,
    isMarkdown = originalShortMessage.isMarkdown,
    llmBenchmarkResult = originalShortMessage.llmBenchmarkResult,
    accelerator = originalShortMessage.accelerator,
    hideSenderLabel = originalShortMessage.hideSenderLabel,
  )
}

// Restored session media is read from files the session proto points at.
// Decoding/reading them unbounded meant one oversized or corrupt file (or a
// long session with many full-size images, all decoded up front) OOM-crashed
// the app every time that history entry was opened. Live attachments are at
// most 1024px (picker) / 2048px (skill results) and clips are capped at
// MAX_AUDIO_CLIP_DURATION_SEC (30s, ~1MB of 16kHz PCM), so these bounds do
// not change any legitimately saved session.
private const val MAX_RESTORED_IMAGE_DIMENSION = 2048
private const val MAX_RESTORED_AUDIO_BYTES = 16L * 1024 * 1024

private fun decodeBoundedBitmapFile(path: String): Bitmap? {
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeFile(path, bounds)
  if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
    return null
  }
  var sampleSize = 1
  while (
    bounds.outWidth / sampleSize > MAX_RESTORED_IMAGE_DIMENSION ||
      bounds.outHeight / sampleSize > MAX_RESTORED_IMAGE_DIMENSION
  ) {
    sampleSize *= 2
  }
  val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
  return BitmapFactory.decodeFile(path, options)
}

private fun readBoundedAudioFile(path: String): ByteArray? {
  val file = File(path)
  val length = file.length()
  if (length <= 0L || length > MAX_RESTORED_AUDIO_BYTES) {
    return null
  }
  val bytes = file.readBytes()
  // The file could have grown between length() and the read.
  return bytes.takeIf { it.size.toLong() <= MAX_RESTORED_AUDIO_BYTES }
}

internal fun chatSideFromProto(side: com.simorgh.proto.ChatSideProto): ChatSide {
  return when (side) {
    com.simorgh.proto.ChatSideProto.CHAT_SIDE_USER -> ChatSide.USER
    com.simorgh.proto.ChatSideProto.CHAT_SIDE_MODEL -> ChatSide.AGENT
    com.simorgh.proto.ChatSideProto.CHAT_SIDE_SYSTEM -> ChatSide.SYSTEM
    else -> ChatSide.AGENT
  }
}

/**
 * Deserializes a list of [com.simorgh.proto.ChatMessageProto] into a list of [ChatMessage].
 */
private fun deserializeProtoMessages(
  protos: List<com.simorgh.proto.ChatMessageProto>
): List<ChatMessage> {
  return protos.mapNotNull { proto ->
    val side = chatSideFromProto(proto.side)

    when (proto.messageType) {
      "TEXT" ->
        ChatMessageText(
          content = proto.content,
          side = side,
          latencyMs = proto.latencyMs,
          isMarkdown = proto.isMarkdown,
          accelerator = proto.accelerator,
          hideSenderLabel = proto.hideSenderLabel,
        )
      "THINKING" ->
        ChatMessageThinking(
          content = proto.content,
          side = side,
          inProgress = proto.inProgress,
          accelerator = proto.accelerator,
          hideSenderLabel = proto.hideSenderLabel,
        )
      "INFO" -> ChatMessageInfo(content = proto.content)
      "WARNING" -> ChatMessageWarning(content = proto.content)
      "ERROR" -> ChatMessageError(content = proto.content)
      "IMAGE" -> {
        // Keep each decoded bitmap paired with its own path: a missing or
        // corrupt file used to drop out of bitmaps but stay in
        // persistedPaths, so every re-save re-registered the dead path
        // forever and the two lists no longer lined up.
        val restoredImages =
          proto.imageFilePathsList.mapNotNull { path ->
            runCatching { decodeBoundedBitmapFile(path) }.getOrNull()?.let { path to it }
          }
        if (restoredImages.isEmpty()) return@mapNotNull null
        val bitmaps = restoredImages.map { it.second }
        ChatMessageImage(
          bitmaps = bitmaps,
          imageBitMaps = bitmaps.map { it.asImageBitmap() },
          side = side,
          latencyMs = proto.latencyMs,
          accelerator = proto.accelerator,
          hideSenderLabel = proto.hideSenderLabel,
          persistedPaths = restoredImages.map { it.first },
        )
      }
      "AUDIO_CLIP" -> {
        val audioClipProto = proto.audioClipsList.firstOrNull() ?: return@mapNotNull null
        val audioData =
          runCatching { readBoundedAudioFile(audioClipProto.filePath) }.getOrNull()
            ?: return@mapNotNull null
        ChatMessageAudioClip(
          audioData = audioData,
          // A stored 0/negative rate made duration Infinity and produced an
          // invalid WAV header when the clip was re-sent to the model.
          sampleRate = audioClipProto.sampleRate.takeIf { it > 0 } ?: 16000,
          side = side,
          latencyMs = proto.latencyMs,
          persistedPath = audioClipProto.filePath,
        )
      }
      else ->
        ChatMessageText(
          content = proto.content,
          side = side,
          latencyMs = proto.latencyMs,
          isMarkdown = proto.isMarkdown,
          accelerator = proto.accelerator,
          hideSenderLabel = proto.hideSenderLabel,
        )
    }
  }
}



