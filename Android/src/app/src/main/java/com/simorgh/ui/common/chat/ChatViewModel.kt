package com.simorgh.ui.common.chat

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.common.processLlmResponse
import com.simorgh.data.ConfigKeys
import com.simorgh.data.Model
import com.simorgh.proto.AudioMessageProto
import com.simorgh.proto.ChatMessageProto
import com.simorgh.proto.ChatSessionProto
import com.simorgh.proto.ChatSideProto
import com.simorgh.proto.UserData
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AGChatViewModel"

data class ChatUiState(
  /** Indicates whether the runtime is currently processing a message. */
  val inProgress: Boolean = false,

  /** Indicates whether the session is being reset. */
  val isResettingSession: Boolean = false,

  /**
   * Indicates whether the model is preparing (before outputting any result and after initializing).
   */
  val preparing: Boolean = false,

  /** A map of model names to lists of chat messages. */
  val messagesByModel: Map<String, MutableList<ChatMessage>> = mapOf(),

  /** A map of model names to the currently streaming chat message. */
  val streamingMessagesByModel: Map<String, ChatMessage> = mapOf(),
)

/** ViewModel responsible for managing the chat UI state and handling chat-related operations. */
abstract class ChatViewModel(val userDataDataStore: DataStore<UserData>? = null) : ViewModel() {
  var currentSessionId: String = UUID.randomUUID().toString()

  private val _uiState = MutableStateFlow(createUiState())

  // Streaming callbacks arrive on inference threads while the UI mutates the
  // same state on the main thread. Every mutator below reads _uiState.value,
  // edits a copy and writes it back, so without this lock two concurrent
  // updates start from the same snapshot and the later one silently drops
  // the earlier one's message or token chunk.
  private val stateLock = Any()

  // Session save/delete/rename/clear must run in submission order. Each used
  // to launch on the shared IO pool, so a slow older save (image compression)
  // could finish after a newer one and silently roll the stored session back
  // to the older snapshot; a pending save could likewise resurrect a session
  // the user had just deleted. limitedParallelism(1) is a FIFO queue.
  private val sessionIoDispatcher = Dispatchers.IO.limitedParallelism(1)

  // Session persistence does real file/DataStore IO (PNG compression of chat
  // images, audio writes, proto updates). None of it was guarded: a full disk
  // or an unreadable media file threw inside viewModelScope.launch and
  // crashed the app just for sending a message, instead of merely losing that
  // save. Run every session operation through here so IO failures are logged
  // and dropped; cancellation still propagates.
  private fun launchSessionIo(operation: String, block: suspend () -> Unit) {
    viewModelScope.launch(sessionIoDispatcher) {
      try {
        block()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Failed to $operation chat session", e)
      }
    }
  }

  val uiState = _uiState.asStateFlow()

  val historySessions: StateFlow<List<ChatSessionProto>> =
    userDataDataStore
      ?.data
      ?.map { userData -> userData.chatSessionsList.sortedByDescending { it.timestampMs } }
      ?.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      ) ?: MutableStateFlow(emptyList())

  fun addMessage(model: Model, message: ChatMessage) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    newMessagesByModel[model.name] = newMessages
    // Remove prompt template message if it is the current last message.
    if (newMessages.size > 0 && newMessages.last().type == ChatMessageType.PROMPT_TEMPLATES) {
      newMessages.removeAt(newMessages.size - 1)
    }
    newMessages.add(message)
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun insertMessageAfter(model: Model, anchorMessage: ChatMessage, messageToAdd: ChatMessage) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    newMessagesByModel[model.name] = newMessages
    // Find the index of the anchor message
    val anchorIndex = newMessages.indexOf(anchorMessage)
    if (anchorIndex != -1) {
      // Insert the new message after the anchor message
      newMessages.add(anchorIndex + 1, messageToAdd)
    }
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun removeMessageAt(model: Model, index: Int) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList()
    if (newMessages != null) {
      newMessagesByModel[model.name] = newMessages
      if (index >= 0 && index < newMessages.size) {
        newMessages.removeAt(index)
      }
    }
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun removeLastMessage(model: Model) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.size > 0) {
      newMessages.removeAt(newMessages.size - 1)
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun clearAllMessages(model: Model) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    newMessagesByModel[model.name] = mutableListOf()
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun getLastMessage(model: Model): ChatMessage? {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).lastOrNull()
  }

  fun getLastMessageWithType(model: Model, type: ChatMessageType): ChatMessage? {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).lastOrNull { it.type == type }
  }

  fun getLastMessageWithTypeAndSide(
    model: Model,
    type: ChatMessageType,
    side: ChatSide,
  ): ChatMessage? {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).lastOrNull {
      it.type == type && it.side == side
    }
  }

  fun updateLastThinkingMessageContentIncrementally(model: Model, partialContent: String) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.isNotEmpty()) {
      val lastMessage = newMessages.last()
      if (lastMessage is ChatMessageThinking) {
        val newContent = processLlmResponse(response = "${lastMessage.content}${partialContent}")
        val newLastMessage =
          ChatMessageThinking(
            content = newContent,
            inProgress = lastMessage.inProgress,
            side = lastMessage.side,
            hideSenderLabel = lastMessage.hideSenderLabel,
            accelerator = lastMessage.accelerator,
          )
        newMessages.removeAt(newMessages.size - 1)
        newMessages.add(newLastMessage)
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun updateLastTextMessageContentIncrementally(
    model: Model,
    partialContent: String,
    latencyMs: Float,
  ) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.isNotEmpty()) {
      val lastMessage = newMessages.last()
      if (lastMessage is ChatMessageText) {
        val newContent = processLlmResponse(response = "${lastMessage.content}${partialContent}")
        val newLastMessage =
          ChatMessageText(
            content = newContent,
            side = lastMessage.side,
            latencyMs = latencyMs,
            accelerator = lastMessage.accelerator,
            hideSenderLabel = lastMessage.hideSenderLabel,
          )
        newMessages.removeAt(newMessages.size - 1)
        newMessages.add(newLastMessage)
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun updateLastTextMessageLlmBenchmarkResult(
    model: Model,
    llmBenchmarkResult: ChatMessageBenchmarkLlmResult,
  ) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.size > 0) {
      val lastMessage = newMessages.last()
      if (lastMessage is ChatMessageText) {
        lastMessage.llmBenchmarkResult = llmBenchmarkResult
        newMessages.removeAt(newMessages.size - 1)
        newMessages.add(lastMessage)
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun replaceLastMessage(model: Model, message: ChatMessage, type: ChatMessageType) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.size > 0) {
      val index = newMessages.indexOfLast { it.type == type }
      if (index >= 0) {
        newMessages[index] = message
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun replaceMessage(model: Model, index: Int, message: ChatMessage) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (index >= 0 && index < newMessages.size) {
      newMessages[index] = message
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun updateStreamingMessage(model: Model, message: ChatMessage) = synchronized(stateLock) {
    val newStreamingMessagesByModel = _uiState.value.streamingMessagesByModel.toMutableMap()
    newStreamingMessagesByModel[model.name] = message
    _uiState.update { it.copy(streamingMessagesByModel = newStreamingMessagesByModel) }
  }

  fun updateCollapsableProgressPanelMessage(
    model: Model,
    title: String,
    inProgress: Boolean,
    doneIcon: ImageVector,
    addItemTitle: String,
    addItemDescription: String,
    customData: Any? = null,
  ) = synchronized(stateLock) {
    val accelerator = model.getStringConfigValue(key = ConfigKeys.ACCELERATOR, defaultValue = "")
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()

    val createNewCollapsableMessage = {
      ChatMessageCollapsableProgressPanel(
        title = title,
        inProgress = inProgress,
        doneIcon = doneIcon,
        items =
          if (addItemTitle.isNotEmpty()) {
            listOf(ProgressPanelItem(title = addItemTitle, description = addItemDescription))
          } else {
            listOf()
          },
        accelerator = accelerator,
        customData = customData,
      )
    }

    if (newMessages.isNotEmpty() && newMessages.last() is ChatMessageLoading) {
      newMessages.removeAt(newMessages.size - 1)
      newMessages.add(createNewCollapsableMessage())
    } else {
      val lastProgressPanelMessage =
        getLastMessageWithType(model = model, type = ChatMessageType.COLLAPSABLE_PROGRESS_PANEL)
      val lastProgressPanelMessageIndex = newMessages.indexOf(lastProgressPanelMessage)
      val lastUserTextMessage =
        getLastMessageWithTypeAndSide(
          model = model,
          type = ChatMessageType.TEXT,
          side = ChatSide.USER,
        )
      val lastUserTextMessageIndex = newMessages.indexOf(lastUserTextMessage)

      // If the last user text message is after the last progress panel message, insert the new
      // collapsable message after the last user text message.
      if (
        lastProgressPanelMessage != null &&
          lastUserTextMessage != null &&
          lastUserTextMessageIndex > lastProgressPanelMessageIndex
      ) {
        newMessages.add(lastUserTextMessageIndex + 1, createNewCollapsableMessage())
      }
      // If the last progress panel message is a collapsable progress panel, update it.
      else if (
        lastProgressPanelMessage != null &&
          lastProgressPanelMessage is ChatMessageCollapsableProgressPanel
      ) {
        val updatedMessage =
          ChatMessageCollapsableProgressPanel(
            title = title,
            accelerator = accelerator,
            inProgress = inProgress,
            doneIcon = doneIcon,
            items =
              lastProgressPanelMessage.items +
                if (addItemTitle.isNotEmpty()) {
                  listOf(ProgressPanelItem(title = addItemTitle, description = addItemDescription))
                } else {
                  listOf()
                },
            customData = lastProgressPanelMessage.customData,
            logMessages = lastProgressPanelMessage.logMessages,
          )
        newMessages[lastProgressPanelMessageIndex] = updatedMessage
      } else {
        // If none of the above conditions match (for example, the chat history for the
        // current model is empty after a model switch during skill execution),
        // simply append a new collapsable progress panel to show the running skill status.
        newMessages.add(createNewCollapsableMessage())
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun addLogMessageToLastCollapsableProgressPanel(model: Model, logMessage: LogMessage) = synchronized(stateLock) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.isNotEmpty()) {
      val lastCollapsableIndex = newMessages.indexOfLast {
        it is ChatMessageCollapsableProgressPanel
      }
      if (lastCollapsableIndex != -1) {
        val lastMessage = newMessages[lastCollapsableIndex] as ChatMessageCollapsableProgressPanel
        val newLogMessages = lastMessage.logMessages + logMessage
        val updatedMessage =
          ChatMessageCollapsableProgressPanel(
            title = lastMessage.title,
            inProgress = lastMessage.inProgress,
            accelerator = lastMessage.accelerator,
            doneIcon = lastMessage.doneIcon,
            items = lastMessage.items,
            logMessages = newLogMessages,
            customData = lastMessage.customData,
          )
        newMessages[lastCollapsableIndex] = updatedMessage
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun setInProgress(inProgress: Boolean) {
    _uiState.update { it.copy(inProgress = inProgress) }
  }

  fun setIsResettingSession(isResettingSession: Boolean) {
    _uiState.update { it.copy(isResettingSession = isResettingSession) }
  }

  fun setPreparing(preparing: Boolean) {
    _uiState.update { it.copy(preparing = preparing) }
  }

  fun addConfigChangedMessage(
    oldConfigValues: Map<String, Any>,
    newConfigValues: Map<String, Any>,
    model: Model,
  ) {
    Log.d(TAG, "Adding config changed message. Old: ${oldConfigValues}, new: $newConfigValues")
    val message =
      ChatMessageConfigValuesChange(
        model = model,
        oldValues = oldConfigValues,
        newValues = newConfigValues,
      )
    addMessage(message = message, model = model)
  }

  fun getMessageIndex(model: Model, message: ChatMessage): Int {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).indexOf(message)
  }

  private fun createUiState(): ChatUiState {
    return ChatUiState()
  }

  // Chat media referenced from saved sessions must live in filesDir, not
  // cacheDir: the system may purge the cache (or the user clears it) while
  // the session proto still points at those paths, silently losing the
  // images/audio of restored chats.
  private fun chatMediaDir(context: Context): File =
    File(context.filesDir, "chat_media").apply { mkdirs() }

  /**
   * Saves the current chat session to the data store.
   *
   * Extracts the first text message to use as the title, converts message models to protos, and
   * updates the persistent storage.
   *
   * @param sessionId Unique identifier for the session.
   * @param messages List of messages to save.
   * @param originalModel The model active when the session was created.
   * @param taskId The task associated with this session.
   */
  fun saveSession(
    sessionId: String,
    messages: List<ChatMessage>,
    originalModel: String,
    taskId: String,
    context: Context? = null,
  ) {
    val messagesSnapshot = messages.toList()
    launchSessionIo("save") {
      val firstTextMessage =
        messagesSnapshot.filterIsInstance<ChatMessageText>().firstOrNull()?.content
      val baseTitle = firstTextMessage?.take(30)?.let { if (it.length == 30) "$it..." else it } ?: "New Chat Session"
      val title = if (com.simorgh.ui.theme.ThemeSettings.aiChatNamingEnabled.value && firstTextMessage != null) {
        val cleanText = firstTextMessage.trim()
        if (cleanText.length > 15) cleanText.take(15) + "..." else cleanText
      } else {
        baseTitle
      }

      val protoMessages = messagesSnapshot.mapNotNull { msg ->
        val builder = ChatMessageProto.newBuilder()
        when (msg) {
          is ChatMessageText -> {
            builder
              .setMessageType("TEXT")
              .setContent(msg.content)
              .setSide(mapChatSide(msg.side))
              .setLatencyMs(msg.latencyMs)
              .setAccelerator(msg.accelerator)
              .setHideSenderLabel(msg.hideSenderLabel)
              .setIsMarkdown(msg.isMarkdown)
          }
          is ChatMessageThinking -> {
            builder
              .setMessageType("THINKING")
              .setContent(msg.content)
              .setSide(mapChatSide(msg.side))
              .setInProgress(msg.inProgress)
              .setAccelerator(msg.accelerator)
              .setHideSenderLabel(msg.hideSenderLabel)
          }
          is ChatMessageInfo -> {
            builder.setMessageType("INFO").setContent(msg.content).setSide(mapChatSide(msg.side))
          }
          is ChatMessageWarning -> {
            builder.setMessageType("WARNING").setContent(msg.content).setSide(mapChatSide(msg.side))
          }
          is ChatMessageError -> {
            builder.setMessageType("ERROR").setContent(msg.content).setSide(mapChatSide(msg.side))
          }
          is ChatMessageImage -> {
            builder
              .setMessageType("IMAGE")
              .setSide(mapChatSide(msg.side))
              .setLatencyMs(msg.latencyMs)
            synchronized(msg) {
              val cachedPaths = msg.persistedPaths
              if (cachedPaths != null) {
                builder.addAllImageFilePaths(cachedPaths)
              } else if (context != null) {
                val writtenPaths = buildList {
                  msg.bitmaps.forEachIndexed { index, bitmap ->
                    // Unique suffix: two image messages saved in the same
                    // millisecond used to share img_<session>_<ms>_<index>.png
                    // and overwrite each other.
                    val fileName =
                      "img_${sessionId}_${System.currentTimeMillis()}_${index}_${UUID.randomUUID()}.png"
                    val file = File(chatMediaDir(context), fileName)
                    val written =
                      try {
                        FileOutputStream(file).use { fos ->
                          bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        }
                      } catch (e: Exception) {
                        Log.e(TAG, "Failed to persist chat image $fileName", e)
                        false
                      }
                    if (written) {
                      add(file.absolutePath)
                      builder.addImageFilePaths(file.absolutePath)
                    } else {
                      // Do not register a missing/truncated image in the
                      // session, and do not leave the partial file behind.
                      file.delete()
                    }
                  }
                }
                // Only cache the paths when every bitmap was written. Caching
                // a partial (or empty) list after a failed write -- e.g. the
                // disk filled mid-save -- made every later save reuse it, so
                // the missing image was lost from the restored session for
                // good even after space freed up. Leaving persistedPaths null
                // retries the whole message on the next save; this save still
                // registers the paths that did get written.
                if (writtenPaths.size == msg.bitmaps.size) {
                  msg.persistedPaths = writtenPaths
                }
              }
            }
          }
          is ChatMessageAudioClip -> {
            builder
              .setMessageType("AUDIO_CLIP")
              .setSide(mapChatSide(msg.side))
              .setLatencyMs(msg.latencyMs)
            synchronized(msg) {
              val cachedPath = msg.persistedPath
              if (cachedPath != null) {
                val audioProto =
                  AudioMessageProto.newBuilder()
                    .setFilePath(cachedPath)
                    .setSampleRate(msg.sampleRate)
                    .build()
                builder.addAudioClips(audioProto)
              } else if (context != null) {
                // Unique suffix: several audio clips saved in one pass land
                // in the same millisecond and used to overwrite one shared
                // audio_<session>_<ms>.pcm, so every clip restored as the last.
                val fileName =
                  "audio_${sessionId}_${System.currentTimeMillis()}_${UUID.randomUUID()}.pcm"
                val file = File(chatMediaDir(context), fileName)
                val written =
                  try {
                    FileOutputStream(file).use { fos -> fos.write(msg.audioData) }
                    true
                  } catch (e: Exception) {
                    Log.e(TAG, "Failed to persist chat audio $fileName", e)
                    false
                  }
                if (written) {
                  msg.persistedPath = file.absolutePath
                  val audioProto =
                    AudioMessageProto.newBuilder()
                      .setFilePath(file.absolutePath)
                      .setSampleRate(msg.sampleRate)
                      .build()
                  builder.addAudioClips(audioProto)
                } else {
                  file.delete()
                }
              }
            }
          }
          else -> return@mapNotNull null
        }
        builder.build()
      }

      val sessionProto =
        ChatSessionProto.newBuilder()
          .setSessionId(sessionId)
          .setTitle(title)
          .setTimestampMs(System.currentTimeMillis())
          .setOriginalModel(originalModel)
          .setTaskId(taskId)
          .addAllMessages(protoMessages)
          .build()

      userDataDataStore?.updateData { userData ->
        val currentSessions = userData.chatSessionsList.toMutableList()
        // Keep the existing title: regenerating it from the first message on
        // every save silently undid the user's manual rename as soon as the
        // next message was saved.
        val existingTitle =
          currentSessions.firstOrNull { it.sessionId == sessionId }?.title?.takeIf {
            it.isNotBlank()
          }
        val sessionToSave =
          if (existingTitle != null && existingTitle != title) {
            sessionProto.toBuilder().setTitle(existingTitle).build()
          } else {
            sessionProto
          }
        currentSessions.removeAll { it.sessionId == sessionId }
        currentSessions.add(sessionToSave)
        userData.toBuilder().clearChatSessions().addAllChatSessions(currentSessions).build()
      }
    }
  }

  /**
   * Deletes a chat session from persistent storage by its ID.
   *
   * @param sessionId The ID of the session to delete.
   */
  fun deleteSession(sessionId: String, context: Context? = null) {
    launchSessionIo("delete") {
      if (context != null) {
        // New media lives in filesDir/chat_media; older sessions may still
        // reference files directly in cacheDir.
        for (dir in listOf(chatMediaDir(context), context.cacheDir)) {
          dir.listFiles()?.forEach { file ->
            if (
              file.name.startsWith("img_${sessionId}_") ||
                file.name.startsWith("audio_${sessionId}_")
            ) {
              file.delete()
            }
          }
        }
      }
      userDataDataStore?.updateData { userData ->
        val currentSessions = userData.chatSessionsList.filter { it.sessionId != sessionId }
        userData.toBuilder().clearChatSessions().addAllChatSessions(currentSessions).build()
      }
    }
  }

  /** Renames a chat session. */
  fun renameSession(sessionId: String, newTitle: String) {
    val trimmedTitle = newTitle.trim()
    if (trimmedTitle.isEmpty()) return
    launchSessionIo("rename") {
      userDataDataStore?.updateData { userData ->
        val currentSessions = userData.chatSessionsList.toMutableList()
        val index = currentSessions.indexOfFirst { it.sessionId == sessionId }
        if (index != -1) {
          val updated = currentSessions[index].toBuilder().setTitle(trimmedTitle).build()
          currentSessions[index] = updated
        }
        userData.toBuilder().clearChatSessions().addAllChatSessions(currentSessions).build()
      }
    }
  }

  /** Clears all saved chat sessions from persistent storage. */
  fun clearAllSessions(context: Context? = null) {
    launchSessionIo("clear") {
      if (context != null) {
        for (dir in listOf(chatMediaDir(context), context.cacheDir)) {
          dir.listFiles()?.forEach { file ->
            if (file.name.startsWith("img_") || file.name.startsWith("audio_")) {
              file.delete()
            }
          }
        }
      }
      userDataDataStore?.updateData { userData -> userData.toBuilder().clearChatSessions().build() }
    }
  }

}

/** Maps the domain [ChatSide] enum to its corresponding proto representation. */
internal fun mapChatSide(side: ChatSide): ChatSideProto {
  return when (side) {
    ChatSide.USER -> ChatSideProto.CHAT_SIDE_USER
    ChatSide.AGENT -> ChatSideProto.CHAT_SIDE_MODEL
    ChatSide.SYSTEM -> ChatSideProto.CHAT_SIDE_SYSTEM
  }
}
