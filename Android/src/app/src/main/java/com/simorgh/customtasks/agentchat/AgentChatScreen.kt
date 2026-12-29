package com.simorgh.customtasks.agentchat

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.simorgh.SimorghEvent
import com.simorgh.R
import com.simorgh.common.AskInfoAgentAction
import com.simorgh.common.AskMcpToolCallPermissionAction
import com.simorgh.common.CallJsAgentAction
import com.simorgh.common.PermissionResult
import com.simorgh.common.RequestPermissionAgentAction
import com.simorgh.common.SkillProgressAgentAction
import com.simorgh.data.AgentSkillsURLs
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.simorgh.firebaseAnalytics
import com.simorgh.ui.common.BaseSimorghWebViewClient
import com.simorgh.ui.common.SimorghWebView
import com.simorgh.ui.common.buildTrackableUrlAnnotatedString
import com.simorgh.ui.common.chat.ChatMessage
import com.simorgh.ui.common.chat.ChatMessageCollapsableProgressPanel
import com.simorgh.ui.common.chat.ChatMessageImage
import com.simorgh.ui.common.chat.ChatMessageText
import com.simorgh.ui.common.chat.ChatMessageType
import com.simorgh.ui.common.chat.ChatMessageWebView
import com.simorgh.ui.common.chat.ChatSide
import com.simorgh.ui.common.chat.LogMessage
import com.simorgh.ui.common.chat.LogMessageLevel
import com.simorgh.ui.common.chat.SendMessageTrigger
import com.simorgh.ui.llmchat.LlmChatScreen
import com.simorgh.ui.llmchat.LlmChatViewModel
import com.simorgh.ui.modelmanager.ModelInitializationStatusType
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.tool
import java.lang.Exception
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

private const val TAG = "AGAgentChatScreen"
private val chatViewJavascriptInterface = ChatWebViewJavascriptInterface()

// Monotonic token identifying one JS skill execution. The result listener is
// a single shared slot on the WebView bridge, so a skill that finishes late
// (after the 60s safety timeout, while the next action is already running)
// used to deliver its result to the NEXT action, completing it with the
// previous skill's data. Each execution now carries a token through the
// generated script and stale results are dropped.
private val jsResultTokenCounter = java.util.concurrent.atomic.AtomicLong(0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentChatScreen(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  navigateUp: () -> Unit,
  agentTools: AgentTools,
  viewModel: LlmChatViewModel = hiltViewModel(),
  skillManagerViewModel: SkillManagerViewModel = hiltViewModel(),
  mcpManagerViewModel: McpManagerViewModel = hiltViewModel(),
  initialQuery: String? = null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  agentTools.context = context
  agentTools.skillManagerViewModel = skillManagerViewModel
  agentTools.mcpManagerViewModel = mcpManagerViewModel
  agentTools.taskId = task.id
  val density = LocalDensity.current
  val windowInfo = LocalWindowInfo.current
  val screenWidthDp = remember { with(density) { windowInfo.containerSize.width.toDp() } }
  var showSkillManagerBottomSheet by remember { mutableStateOf(false) }
  var showMcpManagerBottomSheet by remember { mutableStateOf(false) }
  // Queues, not single slots: a second ask-info / MCP-permission action
  // arriving while a dialog is up (parallel tool calls) used to overwrite
  // the slot, so the first action was never shown or answered and its tool
  // call hung until the permission/secret timeout and then failed as if
  // the user had not answered. The head of each queue is shown; answering
  // or timing out removes it and shows the next.
  val askInfoActionQueue = remember { mutableStateListOf<AskInfoAgentAction>() }
  val mcpPermissionActionQueue = remember {
    mutableStateListOf<AskMcpToolCallPermissionAction>()
  }
  var askInfoInputValue by remember { mutableStateOf("") }
  var webViewRef: WebView? by remember { mutableStateOf(null) }
  val chatWebViewClient = remember { ChatWebViewClient(context = context) }
  var curSystemPrompt by remember { mutableStateOf(task.defaultSystemPrompt) }
  val systemPromptUpdatedMessage = stringResource(R.string.system_prompt_updated)
  var sendMessageTrigger by remember { mutableStateOf<SendMessageTrigger?>(null) }
  var showAlertForDisabledSkill by remember { mutableStateOf(false) }
  var disabledSkillName by remember { mutableStateOf("") }

  // Same queueing for Android permission requests: launching a second
  // request while one is pending overwrote the slot, and the result then
  // completed only the second action while the first timed out as denied.
  val permissionActionQueue = remember { mutableStateListOf<RequestPermissionAgentAction>() }
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      permissionGranted ->
      val action = permissionActionQueue.firstOrNull()
      if (action != null) {
        permissionActionQueue.remove(action)
        action.result.complete(permissionGranted)
      }
    }
  LaunchedEffect(permissionActionQueue.firstOrNull()) {
    val action = permissionActionQueue.firstOrNull() ?: return@LaunchedEffect
    if (action.result.isCompleted) {
      // Timed out while queued behind another request; do not pop a system
      // permission dialog for a tool call that already gave up.
      permissionActionQueue.remove(action)
    } else {
      permissionLauncher.launch(action.permission)
    }
  }

  LaunchedEffect(task) { viewModel.loadSystemPrompt(task) }
  val uiSystemPrompt by viewModel.uiSystemPrompt.collectAsState()

  // Collect UI states from view models. Ensure launched effect is triggered when the UI state is
  // updated.
  val llmChatUiState by viewModel.uiState.collectAsState()
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val skillUiState by skillManagerViewModel.uiState.collectAsState()
  val mcpUiState by mcpManagerViewModel.uiState.collectAsState()

  val skillCount = skillUiState.skills.count { it.skill.selected }
  val mcpCount = mcpUiState.mcpServers.count { it.mcpServer.enabled }
  val mcpToolsCount =
    mcpUiState.mcpServers
      .filter { it.mcpServer.enabled }
      .sumOf { it.mcpServer.toolsList.count { tool -> tool.enabled } }

  LaunchedEffect(uiSystemPrompt, mcpToolsCount) {
    curSystemPrompt = getEffectiveBaseSystemPrompt(uiSystemPrompt, mcpToolsCount > 0)
  }

  val selectedModel = modelManagerUiState.selectedModel
  val modelInitStatus = modelManagerUiState.modelInitializationStatus[selectedModel.name]

  var initialQueryConsumed by remember { mutableStateOf(false) }

  LaunchedEffect(
    llmChatUiState.isResettingSession,
    modelInitStatus?.status,
    selectedModel.name,
    initialQuery,
  ) {
    // Send the optional initial query to the model if the model is initialized and the initial
    // query is not consumed yet.
    if (
      // Blank (e.g. deeplink ?query=%20%20) must not auto-send a
      // whitespace-only user message and start a generation for it.
      !initialQuery.isNullOrBlank() &&
        !initialQueryConsumed &&
        modelInitStatus?.status == ModelInitializationStatusType.INITIALIZED &&
        !llmChatUiState.isResettingSession
    ) {
      initialQueryConsumed = true
      sendMessageTrigger =
        SendMessageTrigger(
          model = selectedModel,
          messages = listOf(ChatMessageText(content = initialQuery, side = ChatSide.USER)),
        )
    }
  }

  LlmChatScreen(
    modelManagerViewModel = modelManagerViewModel,
    taskId = BuiltInTaskId.LLM_AGENT_CHAT,
    navigateUp = navigateUp,
    skillCount = skillCount,
    mcpCount = mcpCount,
    mcpToolsCount = mcpToolsCount,
    onFirstToken = { model ->
      scope.launch(Dispatchers.Main) {
        updateProgressPanel(viewModel = viewModel, model = model, agentTools = agentTools)
      }
    },
    onGenerateResponseStart = {
      // Drop tool results left over from an earlier turn. The queues are
      // only drained in onGenerateResponseDone, which never fires when a
      // generation is stopped or errors after a skill already produced an
      // image/webview -- so the stale result was appended to the NEXT
      // successful turn (even in a fresh session after a reset), as if
      // that turn had produced it. This fires when the generation
      // actually starts (queued requests included), before any tool call
      // of this turn, and after the previous turn's synchronous drain.
      synchronized(agentTools.resultImagesToShow) { agentTools.resultImagesToShow.clear() }
      synchronized(agentTools.resultWebviewsToShow) { agentTools.resultWebviewsToShow.clear() }
    },
    onGenerateResponseDone = { model ->
      // Drain synchronously, not via a Main launch: finishGeneration()
      // starts the next queued generation right after onDone returns, and
      // its onGenerateResponseStart clear would beat a posted drain and
      // eat this turn's results. addMessage/updateProgressPanel are
      // thread-safe, and bitmap decoding does not belong on Main anyway.
      run {
        // Show every image produced by tools this turn (drain the queue
        // first so a result produced while we add messages is not lost).
        val resultImages =
          synchronized(agentTools.resultImagesToShow) {
            agentTools.resultImagesToShow.toList().also { agentTools.resultImagesToShow.clear() }
          }
        for (resultImage in resultImages) {
          resultImage.base64?.let { base64 ->
            decodeBase64ToBitmap(base64String = base64)?.let { bitmap ->
              viewModel.addMessage(
                model = model,
                message =
                  ChatMessageImage(
                    bitmaps = listOf(bitmap),
                    imageBitMaps = listOf(bitmap.asImageBitmap()),
                    side = ChatSide.AGENT,
                    maxSize = (screenWidthDp.value * 0.8).toInt(),
                    latencyMs = -1.0f,
                    hideSenderLabel = true,
                  ),
              )
            }
          }
        }

        // Show every webview produced by tools this turn.
        val resultWebviews =
          synchronized(agentTools.resultWebviewsToShow) {
            agentTools.resultWebviewsToShow.toList().also {
              agentTools.resultWebviewsToShow.clear()
            }
          }
        for (webview in resultWebviews) {
          val url = webview.url ?: ""
          val iframe = webview.iframe == true
          val aspectRatio = webview.aspectRatio ?: 1.333f
          viewModel.addMessage(
            model = model,
            message =
              ChatMessageWebView(
                url = url,
                iframe = iframe,
                aspectRatio = aspectRatio,
                hideSenderLabel = true,
              ),
          )
        }
        updateProgressPanel(viewModel = viewModel, model = model, agentTools = agentTools)
      }
    },
    onResetSessionClickedOverride = { task, _, initialMessages, clearHistory, onDone ->
      resetSessionWithCurrentSkillsAndMcps(
        viewModel,
        modelManagerViewModel,
        skillManagerViewModel,
        task,
        curSystemPrompt,
        agentTools,
        onDone = { onDone() },
        initialMessages = initialMessages,
        clearHistory = clearHistory,
      )
    },
    onSkillClicked = { showSkillManagerBottomSheet = true },
    onMcpClicked = { showMcpManagerBottomSheet = true },
    getActiveSkills = {
      skillManagerViewModel.getSelectedSkills().map { skill ->
        skillManagerViewModel.getSkillShortId(skill)
      }
    },
    composableBelowMessageList = { model ->
      val actionChannel = agentTools.actionChannel
      // One shared WebView + one result listener execute every CallJs
      // action, so executions must not overlap (see the CallJs branch).
      val callJsMutex = remember { Mutex() }
      val doneIcon = ImageVector.vectorResource(R.drawable.skill)
      // Use rememberUpdatedState to ensure that LaunchedEffect captures the
      // latest active model when the model is switched during an ongoing skill execution.
      val currentModel by androidx.compose.runtime.rememberUpdatedState(model)
      LaunchedEffect(actionChannel) {
        for (action in actionChannel) {
          Log.d(TAG, "Handling action: $action")
          when (action) {
            is SkillProgressAgentAction -> {
              viewModel.updateCollapsableProgressPanelMessage(
                model = currentModel,
                title = action.label,
                inProgress = action.inProgress,
                doneIcon = doneIcon,
                addItemTitle = action.addItemTitle,
                addItemDescription = action.addItemDescription,
                customData = action.customData,
              )
            }
            is CallJsAgentAction -> {
              // Serialize JS executions: they all share one WebView, one
              // page-load listener and one result listener, and this
              // consumer used to dispatch the next action as soon as the
              // script was evaluated. A second CallJs arriving while the
              // first still ran (skill tester opened during a generation,
              // or parallel tool calls) loaded its page over the first,
              // destroying its JS context and replacing its result
              // listener, so the first execution could only ever end in
              // the 60s timeout error even though the skill was fine.
              // Run in a child coroutine so progress/dialog actions behind
              // it in the channel are still processed meanwhile.
              launch {
                callJsMutex.withLock {
                  // Analytics identity comes from the canonical skill
                  // name the caller resolved, anonymized for custom
                  // skills like every other skill event. The old code
                  // derived it from the URL: a remote skill whose URL
                  // had no "/skills/" segment logged its full URL
                  // (userinfo included) to Firebase, and an imported
                  // skill whose dir name differs from its name was
                  // never found, so its executions logged as "xxxx".
                  val skill = skillManagerViewModel.getSkill(name = action.skillName)
                  val skillName = skillManagerViewModel.getSkillAnalyticsName(skill)
                  val skillId = skill?.let { skillManagerViewModel.getSkillShortId(it) } ?: "xxxx"
                  try {
                    // Set up a safety net timeout so we NEVER hang the chat or tool execution
                    launch {
                      delay(60000L) // 60 seconds max
                      if (!action.result.isCompleted) {
                        Log.e(TAG, "JS Execution timed out, completing with error.")
                        Log.d(
                          TAG,
                          "Analytics: skill_execution, capability_name=${task.id}, skill_name=$skillName, success=false, error_type=timeout",
                        )
                        firebaseAnalytics?.logEvent(
                          SimorghEvent.SKILL_EXECUTION.id,
                          Bundle().apply {
                            putString("capability_name", task.id)
                            putString("skill_name", skillName)
                            putString("skill_id", skillId)
                            putBoolean("success", false)
                            putString("error_type", "timeout")
                          },
                        )
                        action.result.complete(
                          "{\"error\": \"Skill execution timed out. Please check network connection.\"}"
                        )
                      }
                    }

                    // Load url. This wait must be bounded: it runs inside the
                    // single actionChannel consumer loop, so a page that never
                    // finishes (offline skill page, error page without
                    // onPageFinished, or a WebView that is not composed yet so
                    // loadUrl is a no-op) used to suspend the loop forever.
                    // The 60s safety net below completed this action's result,
                    // but every later action (progress, ask-info, permission)
                    // was never processed again for the rest of the session.
                    val webView =
                      webViewRef ?: throw IllegalStateException("Skill WebView is not ready")
                    val pageLoaded =
                      withTimeoutOrNull(30_000L) {
                        suspendCancellableCoroutine<Unit> { continuation ->
                          chatWebViewClient.setPageLoadListener {
                            chatWebViewClient.setPageLoadListener(null)
                            if (continuation.isActive) {
                              continuation.resume(Unit)
                            }
                          }
                          continuation.invokeOnCancellation {
                            chatWebViewClient.setPageLoadListener(null)
                          }
                          Log.d(TAG, "Loading url: ${action.url}")
                          webView.loadUrl(action.url)
                        }
                      }
                    if (pageLoaded == null) {
                      chatWebViewClient.setPageLoadListener(null)
                      throw IllegalStateException("Skill page load timed out")
                    }

                    // Execute JS.
                    Log.d(TAG, "Start to run js")
                    val resultToken = jsResultTokenCounter.incrementAndGet()
                    chatViewJavascriptInterface.onResultListener = listener@{ token, result ->
                      if (token != resultToken) {
                        Log.w(TAG, "Dropping stale JS skill result (token $token != $resultToken)")
                        return@listener
                      }
                      Log.d(TAG, "Got result:\n$result")
                      if (!action.result.complete(result)) {
                        // Already completed by the safety timeout; do not log a
                        // second analytics event for the same execution.
                        return@listener
                      }
                      val isSuccess = !result.contains("\"error\":")
                      val errorType = if (isSuccess) "" else "js_error"
                      Log.d(
                        TAG,
                        "Analytics: skill_execution, capability_name=${task.id}, skill_name=$skillName, success=$isSuccess, error_type=$errorType",
                      )
                      firebaseAnalytics?.logEvent(
                        SimorghEvent.SKILL_EXECUTION.id,
                        Bundle().apply {
                          putString("capability_name", task.id)
                          putString("skill_name", skillName)
                          putString("skill_id", skillId)
                          putBoolean("success", isSuccess)
                          putString("error_type", errorType)
                        },
                      )
                    }

                    val safeData = JSONObject.quote(action.data)
                    val safeSecret = JSONObject.quote(action.secret)
                    val script =
                      """
                      (async function() {
                          var startTs = Date.now();
                          while(true) {
                            if (typeof simorgh_get_result === 'function') {
                              break;
                            }
                            await new Promise(resolve=>{
                              setTimeout(resolve, 100)
                            });
                            if (Date.now() - startTs > 10000) {
                              break;
                            }
                          }
                          try {
                            if (typeof simorgh_get_result !== 'function') {
                              throw new Error('simorgh_get_result is not defined by this skill');
                            }
                            var result = await simorgh_get_result($safeData, $safeSecret);
                            SimorghApp.onResultReady($resultToken, String(result == null ? '' : result));
                          } catch (e) {
                            // Without this, a throwing/missing skill function left
                            // the action hanging until the 60s safety timeout.
                            SimorghApp.onResultReady($resultToken, JSON.stringify({error: String((e && e.message) || e)}));
                          }
                      })()
                      """
                        .trimIndent()
                    webView.evaluateJavascript(script, null)
                    // Hold the mutex until this execution actually finishes
                    // (the 60s safety net above bounds it), not just until the
                    // script is dispatched.
                    withTimeoutOrNull(65_000L) {
                      try {
                        action.result.await()
                      } catch (e: CancellationException) {
                        throw e
                      } catch (e: Exception) {
                        // Completed exceptionally elsewhere; already reported.
                      }
                    }
                  } catch (e: CancellationException) {
                    // The consumer loop itself is going away; do not swallow
                    // cancellation or report it as a skill failure.
                    throw e
                  } catch (e: Exception) {
                    Log.d(
                      TAG,
                      "Analytics: skill_execution, capability_name=${task.id}, skill_name=$skillName, success=false, error_type=exception",
                    )
                    firebaseAnalytics?.logEvent(
                      SimorghEvent.SKILL_EXECUTION.id,
                      Bundle().apply {
                        putString("capability_name", task.id)
                        putString("skill_name", skillName)
                        putString("skill_id", skillId)
                        putBoolean("success", false)
                        putString("error_type", "exception")
                      },
                    )
                    action.result.completeExceptionally(e)
                  }
                }
              }
            }
            is AskInfoAgentAction -> {
              askInfoActionQueue.add(action)
            }
            is RequestPermissionAgentAction -> {
              permissionActionQueue.add(action)
            }
            is AskMcpToolCallPermissionAction -> {
              mcpPermissionActionQueue.add(action)
            }
          }
        }
      }

      SimorghWebView(
        modifier = Modifier.size(300.dp),
        onWebViewCreated = { webView ->
          webViewRef = webView
          webView.addJavascriptInterface(chatViewJavascriptInterface, "SimorghApp")
        },
        customWebViewClient = chatWebViewClient,
        onConsoleMessage = { consoleMessage ->
          consoleMessage?.let { curConsoleMessage ->
            // Create a LogMessage from the ConsoleMessage and add it to the progress panel.
            val logMessage =
              LogMessage(
                level =
                  when (curConsoleMessage.messageLevel()) {
                    ConsoleMessage.MessageLevel.LOG -> LogMessageLevel.Info
                    ConsoleMessage.MessageLevel.ERROR -> LogMessageLevel.Error
                    ConsoleMessage.MessageLevel.WARNING -> LogMessageLevel.Warning
                    else -> LogMessageLevel.Info
                  },
                source = curConsoleMessage.sourceId(),
                lineNumber = curConsoleMessage.lineNumber(),
                message = curConsoleMessage.message(),
              )
            viewModel.addLogMessageToLastCollapsableProgressPanel(
              model = model,
              logMessage = logMessage,
            )
            Log.d(
              TAG,
              "${curConsoleMessage.message()} " +
                "-- From line ${curConsoleMessage.lineNumber()} of ${curConsoleMessage.sourceId()}",
            )
          }
        },
      )
    },
    allowEditingSystemPrompt = true,
    curSystemPrompt = curSystemPrompt,
    onSystemPromptChanged = { newPrompt ->
      curSystemPrompt = newPrompt
      val toolsPrompt = agentTools.mcpManagerViewModel.getToolsPrompt()
      viewModel.applySystemPromptChange(
        task = task,
        model = modelManagerViewModel.uiState.value.selectedModel,
        newPrompt = newPrompt,
        systemPromptUpdatedMessage = systemPromptUpdatedMessage,
        buildSystemInstruction = { effectivePrompt ->
          injectSkillsAndMcpTools(
            baseSystemPrompt =
              getEffectiveBaseSystemPrompt(effectivePrompt, toolsPrompt.isNotEmpty()),
            skills = skillManagerViewModel.getSelectedSkills(),
            toolsPrompt = toolsPrompt,
          )
        },
        tools = listOf(tool(agentTools)),
        enableConversationConstrainedDecoding = true,
      )
    },
    emptyStateComposable = { model ->
      val uiState by viewModel.uiState.collectAsState()
      val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
      val modelInitializationStatus = modelManagerUiState.modelInitializationStatus[model.name]
      Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
          !WindowInsets.isImeVisible,
          enter = fadeIn(animationSpec = tween(200)),
          exit = fadeOut(animationSpec = tween(200)),
        ) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
              modifier =
                Modifier.align(Alignment.Center)
                  .padding(horizontal = 48.dp)
                  .padding(bottom = 48.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                stringResource(R.string.introducing),
                style = MaterialTheme.typography.headlineSmall,
              )
              Text(
                stringResource(R.string.agent_skills),
                style =
                  MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Medium,
                    brush =
                      Brush.linearGradient(colors = listOf(Color(0xFF85B1F8), Color(0xFF3174F1))),
                  ),
                modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
              )
              Text(
                buildAnnotatedString {
                  append(stringResource(R.string.agent_chat_intro_part1))
                  append(stringResource(R.string.agent_chat_intro_part2))
                  append(stringResource(R.string.agent_chat_intro_part3))
                  append(stringResource(R.string.agent_chat_intro_part4))
                  append(stringResource(R.string.agent_chat_intro_part5))
                },
                style =
                  MaterialTheme.typography.headlineSmall.copy(fontSize = 16.sp, lineHeight = 22.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        Row(
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          for (promptChip in TRYOUT_CHIPS) {
            if (
              promptChip.skillName == "learn-something-new" &&
                selectedModel.name != "Gemma-4-E4B-it"
            ) {
              continue
            }
            FilledTonalButton(
              enabled =
                modelInitializationStatus?.status == ModelInitializationStatusType.INITIALIZED &&
                  !uiState.isResettingSession,
              onClick = {
                // Skill is selected, trigger sending the message.
                if (skillManagerViewModel.isSkillSelected(promptChip.skillName)) {
                  val prompt = context.getString(promptChip.promptRes)
                  val label = context.getString(promptChip.labelRes)
                  sendMessageTrigger =
                    SendMessageTrigger(
                      model = model,
                      messages =
                        listOf(ChatMessageText(content = prompt, side = ChatSide.USER)),
                    )
                  firebaseAnalytics?.logEvent(
                    SimorghEvent.BUTTON_CLICKED.id,
                    Bundle().apply {
                      putString("event_type", "agent_skills_prompt_chip")
                      putString("button_id", label)
                    },
                  )
                }
                // Skill is not selected, show alert dialog.
                else {
                  disabledSkillName = promptChip.skillName
                  showAlertForDisabledSkill = true
                }
              },
              contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
              Icon(promptChip.icon, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(stringResource(promptChip.labelRes))
            }
          }
        }
      }
    },
    sendMessageTrigger = sendMessageTrigger,
  )

  askInfoActionQueue.firstOrNull()?.let { action ->
    // The tool side waits with a timeout and cancels the result deferred
    // when it expires (see AgentTools.awaitOrNullOnTimeout). Without this,
    // the dialog stayed up after the wait was already given up: the user
    // could type a secret into a dead dialog, complete() silently no-oped,
    // and the secret was lost while looking saved. Dismiss as soon as the
    // result is cancelled; a normal completion (cause == null) is handled
    // by onDone/onDismiss below.
    LaunchedEffect(action) {
      // Fresh input per queued action: resetting on arrival used to wipe
      // what the user was typing when a second action landed mid-dialog.
      askInfoInputValue = ""
      action.result.invokeOnCompletion { cause ->
        if (cause != null) {
          askInfoActionQueue.remove(action)
        }
      }
    }
    SecretEditorDialog(
      title = action.dialogTitle,
      fieldLabel = action.fieldLabel,
      value = askInfoInputValue,
      onValueChange = { askInfoInputValue = it },
      onDone = {
        action.result.complete(askInfoInputValue)
        askInfoActionQueue.remove(action)
      },
      onDismiss = {
        action.result.complete("")
        askInfoActionQueue.remove(action)
      },
    )
  }

  mcpPermissionActionQueue.firstOrNull()?.let { action ->
    // Same stale-dialog guard as the secret dialog above: the permission
    // wait times out after 120s and cancels the deferred, but the dialog
    // used to stay up. Tapping "always allow" on that dead dialog still
    // persisted the always-allow grant below even though the tool call it
    // belonged to had already failed -- a permanent permission granted
    // from a request that no longer exists. Dismiss on cancellation, and
    // only persist the grant when complete() actually delivered the
    // answer to a still-waiting tool call.
    LaunchedEffect(action) {
      action.result.invokeOnCompletion { cause ->
        if (cause != null) {
          mcpPermissionActionQueue.remove(action)
        }
      }
    }
    McpToolCallPermissionDialog(
      toolName = action.toolName,
      argument = action.argument,
      onResult = { result ->
        val delivered = action.result.complete(result)
        if (delivered && result == PermissionResult.ALWAYS_ALLOW) {
          // Persist on the server that actually ran the tool, carried on the
          // action. Looking the server up by tool name here picked the first
          // server exporting a same-named tool -- possibly a disabled one --
          // so the grant landed on the wrong server (which then ran its
          // same-named tool with no dialog) while the real server kept
          // prompting on every call.
          mcpManagerViewModel.setMcpToolAlwaysAllow(
            url = action.serverUrl,
            toolName = action.toolName,
            alwaysAllow = true,
          )
        }
        mcpPermissionActionQueue.remove(action)
      },
    )
  }

  if (showSkillManagerBottomSheet) {
    SkillManagerBottomSheet(
      agentTools = agentTools,
      skillManagerViewModel = skillManagerViewModel,
      onDismiss = { selectedSkillsChanged ->
        // Hide sheet.
        showSkillManagerBottomSheet = false

        // Reset session when selected skills changed.
        if (selectedSkillsChanged) {
          Log.d(TAG, "Selected skill changed. Resetting conversation.")
          resetSessionWithCurrentSkillsAndMcps(
            viewModel,
            modelManagerViewModel,
            skillManagerViewModel,
            task,
            curSystemPrompt,
            agentTools,
          )
        }
      },
    )
  }

  if (showMcpManagerBottomSheet) {
    McpManagerBottomSheet(
      mcpManagerViewModel = mcpManagerViewModel,
      onDismiss = { selectMcpsAndToolsChanged ->
        showMcpManagerBottomSheet = false
        if (selectMcpsAndToolsChanged) {
          Log.d(TAG, "Selected MCPs or tools changed. Resetting conversation.")
          resetSessionWithCurrentSkillsAndMcps(
            viewModel,
            modelManagerViewModel,
            skillManagerViewModel,
            task,
            curSystemPrompt,
            agentTools,
          )
        }
      },
    )
  }

  if (showAlertForDisabledSkill) {
    AlertDialog(
      onDismissRequest = { showAlertForDisabledSkill = false },
      title = { Text(stringResource(R.string.skill_disabled_title, disabledSkillName)) },
      text = { Text(stringResource(R.string.enable_skill_dialog_content)) },
      confirmButton = {
        Button(onClick = { showAlertForDisabledSkill = false }) {
          Text(stringResource(R.string.ok))
        }
      },
    )
  }
}

private fun updateProgressPanel(viewModel: LlmChatViewModel, model: Model, agentTools: AgentTools) {
  // Update status.
  val lastProgressPanelMessage =
    viewModel.getLastMessageWithType(
      model = model,
      type = ChatMessageType.COLLAPSABLE_PROGRESS_PANEL,
    )
  if (
    lastProgressPanelMessage != null &&
      lastProgressPanelMessage is ChatMessageCollapsableProgressPanel
  ) {
    if (lastProgressPanelMessage.title.startsWith("Loading")) {
      agentTools.sendAgentAction(
        SkillProgressAgentAction(
          label = lastProgressPanelMessage.title.replace("Loading", "Loaded"),
          inProgress = false,
        )
      )
    } else if (lastProgressPanelMessage.title.startsWith("Calling")) {
      agentTools.sendAgentAction(
        SkillProgressAgentAction(
          label = lastProgressPanelMessage.title.replace("Calling", "Called"),
          inProgress = false,
        )
      )
    } else if (lastProgressPanelMessage.title.startsWith("Executing")) {
      agentTools.sendAgentAction(
        SkillProgressAgentAction(
          label = lastProgressPanelMessage.title.replace("Executing", "Executed"),
          inProgress = false,
        )
      )
    } else {
      agentTools.sendAgentAction(
        SkillProgressAgentAction(label = lastProgressPanelMessage.title, inProgress = false)
      )
    }
  }
}

private fun resetSessionWithCurrentSkillsAndMcps(
  viewModel: LlmChatViewModel,
  modelManagerViewModel: ModelManagerViewModel,
  skillManagerViewModel: SkillManagerViewModel,
  task: Task,
  curSystemPrompt: String,
  agentTools: AgentTools,
  onDone: (Model) -> Unit = {},
  initialMessages: List<ChatMessage> = listOf(),
  clearHistory: Boolean = true,
) {
  val model = modelManagerViewModel.uiState.value.selectedModel
  val litertMessages = initialMessages.mapNotNull { chatMessage ->
    if (chatMessage is ChatMessageText) {
      if (chatMessage.side == ChatSide.USER) {
        Message.user(chatMessage.content)
      } else {
        Message.model(chatMessage.content)
      }
    } else null
  }
  val toolsPrompt = agentTools.mcpManagerViewModel.getToolsPrompt()
  val actualSystemPrompt = getEffectiveBaseSystemPrompt(curSystemPrompt, toolsPrompt.isNotEmpty())
  viewModel.resetSession(
    task = task,
    model = model,
    systemInstruction =
      injectSkillsAndMcpTools(
        baseSystemPrompt = actualSystemPrompt,
        skills = skillManagerViewModel.getSelectedSkills(),
        toolsPrompt = toolsPrompt,
      ),
    tools = listOf(tool(agentTools)),
    supportImage = model.llmSupportImage,
    supportAudio = model.llmSupportAudio,
    onDone = { onDone(model) },
    enableConversationConstrainedDecoding = true,
    initialMessages = litertMessages,
    clearHistory = clearHistory,
  )
}

class ChatWebViewJavascriptInterface {
  var onResultListener: ((Long, String) -> Unit)? = null

  @JavascriptInterface
  fun onResultReady(token: Long, result: String) {
    onResultListener?.invoke(token, result)
  }
}

class ChatWebViewClient(val context: Context) : BaseSimorghWebViewClient(context = context) {
  private var onPageLoaded: (() -> Unit)? = null

  fun setPageLoadListener(listener: (() -> Unit)?) {
    onPageLoaded = listener
  }

  override fun onPageFinished(view: WebView?, url: String?) {
    super.onPageFinished(view, url)
    Log.d(TAG, "page loaded")
    onPageLoaded?.invoke()
  }
}



