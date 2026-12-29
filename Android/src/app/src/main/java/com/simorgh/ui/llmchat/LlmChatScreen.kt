package com.simorgh.ui.llmchat

import androidx.hilt.navigation.compose.hiltViewModel

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.simorgh.common.decodeSampledBitmapFromUri
import com.simorgh.SimorghEvent
import com.simorgh.R
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Model
import com.simorgh.data.ModelCapability
import com.simorgh.data.RuntimeType
import com.simorgh.data.Task
import com.simorgh.firebaseAnalytics
import com.simorgh.ui.common.chat.ChatMessage
import com.simorgh.ui.common.chat.ChatMessageAudioClip
import com.simorgh.ui.common.chat.ChatMessageFile
import com.simorgh.ui.common.chat.ChatMessageImage
import com.simorgh.ui.common.chat.ChatMessageText
import com.simorgh.ui.common.chat.ChatMessageWarning
import com.simorgh.ui.common.chat.ChatSide
import com.simorgh.ui.common.chat.ChatView
import com.simorgh.ui.common.chat.SendMessageTrigger
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Message

private const val TAG = "AGLlmChatScreen"

@Composable
fun LlmChatScreen(
  modelManagerViewModel: ModelManagerViewModel,
  navigateUp: () -> Unit,
  modifier: Modifier = Modifier,
  taskId: String = BuiltInTaskId.LLM_CHAT,
  onFirstToken: (Model) -> Unit = {},
  onGenerateResponseDone: (Model) -> Unit = {},
  onGenerateResponseStart: (Model) -> Unit = {},
  onSkillClicked: () -> Unit = {},
  onMcpClicked: () -> Unit = {},
  onResetSessionClickedOverride: ((Task, Model, List<ChatMessage>, Boolean, () -> Unit) -> Unit)? =
    null,
  composableBelowMessageList: @Composable (Model) -> Unit = {},
  viewModel: LlmChatViewModel = hiltViewModel(),
  allowEditingSystemPrompt: Boolean = false,
  curSystemPrompt: String = "",
  onSystemPromptChanged: (String) -> Unit = {},
  emptyStateComposable: @Composable (Model) -> Unit = {},
  sendMessageTrigger: SendMessageTrigger? = null,
  getActiveSkills: () -> List<String> = { emptyList() },
  skillCount: Int = 0,
  mcpCount: Int = 0,
  mcpToolsCount: Int = 0,
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val selectedModel = modelManagerUiState.selectedModel

  ChatViewWrapper(
    viewModel = viewModel,
    modelManagerViewModel = modelManagerViewModel,
    taskId = taskId,
    navigateUp = navigateUp,
    modifier = modifier,
    onSkillClicked = onSkillClicked,
    onMcpClicked = onMcpClicked,
    onFirstToken = onFirstToken,
    onGenerateResponseDone = onGenerateResponseDone,
    onGenerateResponseStart = onGenerateResponseStart,
    onResetSessionClickedOverride = onResetSessionClickedOverride,
    composableBelowMessageList = composableBelowMessageList,
    allowEditingSystemPrompt = allowEditingSystemPrompt,
    curSystemPrompt = curSystemPrompt,
    skillCount = skillCount,
    mcpCount = mcpCount,
    mcpToolsCount = mcpToolsCount,
    onSystemPromptChanged = onSystemPromptChanged,
    emptyStateComposable = { model -> },
    sendMessageTrigger = sendMessageTrigger,
    showImagePicker = selectedModel.llmSupportImage,
    showAudioPicker = selectedModel.llmSupportAudio,
    getActiveSkills = getActiveSkills,
  )
}

@Composable
fun LlmAskImageScreen(
  modelManagerViewModel: ModelManagerViewModel,
  navigateUp: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: LlmAskImageViewModel = hiltViewModel(),
  allowEditingSystemPrompt: Boolean = false,
  curSystemPrompt: String = "",
  onSystemPromptChanged: (String) -> Unit = {},
) {
  ChatViewWrapper(
    viewModel = viewModel,
    modelManagerViewModel = modelManagerViewModel,
    taskId = BuiltInTaskId.LLM_ASK_IMAGE,
    navigateUp = navigateUp,
    modifier = modifier,
    allowEditingSystemPrompt = allowEditingSystemPrompt,
    curSystemPrompt = curSystemPrompt,
    onSystemPromptChanged = onSystemPromptChanged,
    showImagePicker = true,
    showAudioPicker = false,
    emptyStateComposable = { model -> },
  )
}

@Composable
fun LlmAskAudioScreen(
  modelManagerViewModel: ModelManagerViewModel,
  navigateUp: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: LlmAskAudioViewModel = hiltViewModel(),
  allowEditingSystemPrompt: Boolean = false,
  curSystemPrompt: String = "",
  onSystemPromptChanged: (String) -> Unit = {},
) {
  ChatViewWrapper(
    viewModel = viewModel,
    modelManagerViewModel = modelManagerViewModel,
    taskId = BuiltInTaskId.LLM_ASK_AUDIO,
    navigateUp = navigateUp,
    modifier = modifier,
    allowEditingSystemPrompt = allowEditingSystemPrompt,
    curSystemPrompt = curSystemPrompt,
    onSystemPromptChanged = onSystemPromptChanged,
    showImagePicker = false,
    showAudioPicker = true,
    emptyStateComposable = { },
  )
}

@Composable
fun ChatViewWrapper(
  viewModel: LlmChatViewModelBase,
  modelManagerViewModel: ModelManagerViewModel,
  taskId: String,
  navigateUp: () -> Unit,
  modifier: Modifier = Modifier,
  onSkillClicked: () -> Unit = {},
  onMcpClicked: () -> Unit = {},
  onFirstToken: (Model) -> Unit = {},
  onGenerateResponseDone: (Model) -> Unit = {},
  onGenerateResponseStart: (Model) -> Unit = {},
  onResetSessionClickedOverride: ((Task, Model, List<ChatMessage>, Boolean, () -> Unit) -> Unit)? =
    null,
  composableBelowMessageList: @Composable (Model) -> Unit = {},
  emptyStateComposable: @Composable (Model) -> Unit = {},
  allowEditingSystemPrompt: Boolean = false,
  curSystemPrompt: String = "",
  onSystemPromptChanged: (String) -> Unit = {},
  sendMessageTrigger: SendMessageTrigger? = null,
  showImagePicker: Boolean = false,
  showAudioPicker: Boolean = false,
  getActiveSkills: () -> List<String> = { emptyList() },
  skillCount: Int = 0,
  mcpCount: Int = 0,
  mcpToolsCount: Int = 0,
) {
  val context = LocalContext.current
  val task = modelManagerViewModel.getTaskById(id = taskId)!!
  val scope = rememberCoroutineScope()

  ChatView(
    task = task,
    viewModel = viewModel,
    modelManagerViewModel = modelManagerViewModel,
    onSendMessage = { model, messages ->
      for (message in messages) {
        viewModel.addMessage(model = model, message = message)
      }

      var text = ""
      var userTypedText = ""
      val images: MutableList<Bitmap> = mutableListOf()
      val audioMessages: MutableList<ChatMessageAudioClip> = mutableListOf()
      
      for (message in messages) {
        when (message) {
          is ChatMessageText -> {
            val content = (if (text.isNotEmpty()) "\n" else "") + message.content
            text += content
            userTypedText += content
          }
          is ChatMessageImage -> {
            images.addAll(message.bitmaps)
          }
          is ChatMessageAudioClip -> {
            audioMessages.add(message)
          }
          is ChatMessageFile -> {
            // Logic for all file types
            if (message.mimeType.startsWith("image/")) {
              try {
                val bitmap = decodeSampledBitmapFromUri(context, message.uri, 1024, 1024)
                if (bitmap != null) {
                  images.add(bitmap)
                } else {
                  // A null decode (revoked grant, corrupt image) used to be
                  // silent: the attachment vanished, and a file-only message
                  // produced no generation and no explanation at all.
                  scope.launch(Dispatchers.Main) {
                    viewModel.addMessage(model, ChatMessageWarning("خواندن فایل ${message.fileName} ممکن نشد."))
                  }
                }
              } catch (e: Exception) {
                Log.e(TAG, "Failed to decode image file", e)
                scope.launch(Dispatchers.Main) {
                  viewModel.addMessage(model, ChatMessageWarning("خواندن فایل ${message.fileName} ممکن نشد."))
                }
              }
            } else {
              // Try to treat as text
              try {
                val inputStream = context.contentResolver.openInputStream(message.uri)
                if (inputStream == null) {
                  // Same silent-vanish case as above: openInputStream returns
                  // null when the provider/grant is gone.
                  scope.launch(Dispatchers.Main) {
                    viewModel.addMessage(model, ChatMessageWarning("خواندن فایل ${message.fileName} ممکن نشد."))
                  }
                }
                inputStream?.use { inputStream ->
                  // Read at most the limit (+1 char to detect overflow). Reading the
                  // whole file first and checking the size afterwards let a huge
                  // attachment exhaust memory before the limit ever applied.
                  val fileText = readTextUpTo(inputStream, MAX_FILE_TEXT_CHARS)

                  // Check if it's likely a binary file or too large
                  val isBinary = fileText?.any { it == '\u0000' } == true
                  val isTooLarge = fileText == null
                  // An empty (or whitespace-only) text file used to fall into
                  // the success branch: only the "file content:" header was
                  // added to the prompt, with no warning, and a file-only
                  // message still started a generation on that header alone.
                  val isEmpty = fileText?.isBlank() == true

                  if (!isBinary && !isTooLarge && !isEmpty) {
                    message.cachedContent = fileText!!
                    text += (if (text.isNotEmpty()) "\n" else "") + "محتوای فایل " + message.fileName + ":\n" + fileText
                  } else if (isEmpty) {
                    scope.launch(Dispatchers.Main) {
                      viewModel.addMessage(model, ChatMessageWarning("فایل ${message.fileName} خالی است."))
                    }
                  } else if (isTooLarge) {
                    scope.launch(Dispatchers.Main) {
                      viewModel.addMessage(model, ChatMessageWarning("فایل ${message.fileName} برای پردازش مستقیم بسیار بزرگ است."))
                    }
                  } else {
                    scope.launch(Dispatchers.Main) {
                      viewModel.addMessage(model, ChatMessageWarning("فرمت فایل ${message.fileName} پشتیبانی نمی‌شود."))
                    }
                  }
                }
              } catch (e: Exception) {
                Log.e(TAG, "Failed to read file", e)
                scope.launch(Dispatchers.Main) {
                  viewModel.addMessage(model, ChatMessageWarning("خواندن فایل ${message.fileName} ممکن نشد."))
                }
              }
            }
          }
        }
      }

      if (text.isNotEmpty() || audioMessages.isNotEmpty() || images.isNotEmpty()) {
        if (userTypedText.trim().isNotEmpty()) {
          modelManagerViewModel.addTextInputHistory(userTypedText.trim())
        }
        viewModel.generateResponse(
          model = model,
          input = text,
          images = images,
          audioMessages = audioMessages,
          onFirstToken = onFirstToken,
          onStart = { onGenerateResponseStart(model) },
          onDone = { onGenerateResponseDone(model) },
          onError = { errorMessage ->
            viewModel.handleError(
              context = context,
              task = task,
              model = model,
              errorMessage = errorMessage,
              modelManagerViewModel = modelManagerViewModel,
            )
          },
          allowThinking = task.allowCapability(ModelCapability.LLM_THINKING, model),
        )

        val activeSkills = getActiveSkills()
        Log.d(
          TAG,
          "Analytics: generate_action, capability_name=${task.id}, active_skills=${activeSkills.joinToString(",")}, active_mcp_servers_count=$mcpCount, active_mcp_tools_count=$mcpToolsCount",
        )
        firebaseAnalytics?.logEvent(
          SimorghEvent.GENERATE_ACTION.id,
          Bundle().apply {
            putString("capability_name", task.id)
            putString("model_id", model.name)
            putBoolean("has_image", images.isNotEmpty())
            putInt("image_count", images.size)
            putBoolean("has_audio", audioMessages.isNotEmpty())
            putInt("audio_count", audioMessages.size)
            putInt("active_skills_count", activeSkills.size)
            putString("active_skills_list", activeSkills.joinToString(","))
            putInt("active_mcp_servers_count", mcpCount)
            putInt("active_mcp_tools_count", mcpToolsCount)
          },
        )
      }
    },
    onRunAgainClicked = { model, message ->
      if (message is ChatMessageText) {
        viewModel.runAgain(
          model = model,
          message = message,
          onError = { errorMessage ->
            viewModel.handleError(
              context = context,
              task = task,
              model = model,
              errorMessage = errorMessage,
              modelManagerViewModel = modelManagerViewModel,
            )
          },
          allowThinking = task.allowCapability(ModelCapability.LLM_THINKING, model),
        )
      }
    },
    onBenchmarkClicked = { _, _, _, _ -> },
    onResetSessionClicked = { model, chatMessages, clearHistory, onDone ->
      val litertMessages = chatMessages.mapNotNull { convertToLitertMessage(it) }
      if (onResetSessionClickedOverride != null) {
        onResetSessionClickedOverride(task, model, chatMessages, clearHistory, onDone)
      } else {
        viewModel.resetSession(
          task = task,
          model = model,
          systemInstruction = Contents.of(curSystemPrompt),
          supportImage = showImagePicker,
          supportAudio = showAudioPicker,
          initialMessages = litertMessages,
          onDone = onDone,
          clearHistory = clearHistory,
        )
      }
    },
    showStopButtonInInputWhenInProgress = true,
    onStopButtonClicked = { model -> viewModel.stopResponse(model = model) },
    onSkillClicked = onSkillClicked,
    onMcpClicked = onMcpClicked,
    navigateUp = navigateUp,
    skillCount = skillCount,
    mcpCount = mcpCount,
    modifier = modifier,
    composableBelowMessageList = composableBelowMessageList,
    showImagePicker = showImagePicker,
    emptyStateComposable = emptyStateComposable,
    allowEditingSystemPrompt = allowEditingSystemPrompt,
    curSystemPrompt = curSystemPrompt,
    onSystemPromptChanged = onSystemPromptChanged,
    sendMessageTrigger = sendMessageTrigger,
    showAudioPicker = showAudioPicker,
  )
}

private fun convertToLitertMessage(chatMessage: ChatMessage): Message? {
  // TODO: Restore image and audio messages to the LLM context.
  // We are currently bypassing them because the image and audio encoder may take
  // too long during chat history loading, which can cause stalls or stream errors.
  if (chatMessage is ChatMessageText) {
    return when (chatMessage.side) {
      ChatSide.USER -> Message.user(chatMessage.content)
      ChatSide.AGENT -> Message.model(chatMessage.content)
      ChatSide.SYSTEM ->
        null // TODO: Support SYSTEM role once we can decide on which system prompt to use.
    }
  } else if (chatMessage is ChatMessageFile) {
    val content = chatMessage.cachedContent
    if (content != null) {
      return when (chatMessage.side) {
        ChatSide.USER -> Message.user("محتوای فایل ${chatMessage.fileName}:\n$content")
        ChatSide.AGENT -> Message.model(content)
        ChatSide.SYSTEM -> null
      }
    }
  }
  return null
}

private const val MAX_FILE_TEXT_CHARS = 500_000

/**
 * Reads up to [maxChars] chars from [inputStream]. Returns null as soon as the input
 * turns out to be longer than [maxChars], without consuming the rest of it.
 */
internal fun readTextUpTo(inputStream: java.io.InputStream, maxChars: Int): String? {
  // Sniff a byte-order mark before decoding. The picker only offers
  // text/plain, but a .txt saved by Windows Notepad as "Unicode" is
  // UTF-16LE with a BOM: decoded as UTF-8 it is full of NUL bytes, so the
  // binary check rejected a perfectly good text file as unsupported, and a
  // UTF-8 BOM leaked into the prompt as a stray U+FEFF. No BOM still means
  // UTF-8, exactly as before.
  val pushback = java.io.PushbackInputStream(inputStream, 3)
  val header = ByteArray(3)
  var headerLength = 0
  while (headerLength < header.size) {
    val read = pushback.read(header, headerLength, header.size - headerLength)
    if (read < 0) break
    headerLength += read
  }
  val (charset, bomLength) =
    when {
      headerLength >= 2 && header[0] == 0xFF.toByte() && header[1] == 0xFE.toByte() ->
        Charsets.UTF_16LE to 2
      headerLength >= 2 && header[0] == 0xFE.toByte() && header[1] == 0xFF.toByte() ->
        Charsets.UTF_16BE to 2
      headerLength >= 3 &&
        header[0] == 0xEF.toByte() &&
        header[1] == 0xBB.toByte() &&
        header[2] == 0xBF.toByte() -> Charsets.UTF_8 to 3
      else -> Charsets.UTF_8 to 0
    }
  if (headerLength > bomLength) {
    pushback.unread(header, bomLength, headerLength - bomLength)
  }
  val reader = java.io.InputStreamReader(pushback, charset).buffered()
  return readTextUpTo(reader, maxChars)
}

internal fun readTextUpTo(reader: java.io.Reader, maxChars: Int): String? {
  val buffer = CharArray(8192)
  val builder = StringBuilder()
  while (true) {
    val remaining = maxChars + 1 - builder.length
    if (remaining <= 0) {
      return null
    }
    val read = reader.read(buffer, 0, minOf(buffer.size, remaining))
    if (read < 0) {
      return builder.toString()
    }
    builder.append(buffer, 0, read)
    if (builder.length > maxChars) {
      return null
    }
  }
}
