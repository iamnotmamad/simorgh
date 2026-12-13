package com.simorgh.ui.common.chat

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Rocket
import androidx.compose.material.icons.outlined.Add
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.simorgh.ui.common.getCartoonOutlineColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material3.Badge
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.simorgh.R
import com.simorgh.common.AudioClip
import com.simorgh.common.convertWavToMonoWithMaxSeconds
import com.simorgh.common.decodeSampledBitmapFromUri
import com.simorgh.common.rotateBitmap
import com.simorgh.data.MAX_AUDIO_CLIP_COUNT
import com.simorgh.data.MAX_IMAGE_COUNT
import com.simorgh.data.MAX_IMAGE_COUNT_AI_CORE
import com.simorgh.data.RuntimeType
import com.simorgh.data.SAMPLE_RATE
import com.simorgh.data.Task
import com.simorgh.ui.common.getTaskIconColor
import com.simorgh.ui.modelmanager.ModelManagerViewModel
import com.simorgh.ui.theme.bodyLargeNarrow
import java.io.FileInputStream
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val TAG = "AGMessageInputText"


/**
 * Composable function to display a text input field for composing chat messages.
 *
 * This function renders a row containing a text field for message input and a send button. It
 * handles message composition, input validation, and sending messages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageInputText(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  curMessage: String,
  isResettingSession: Boolean,
  inProgress: Boolean,
  imageCount: Int,
  audioClipMessageCount: Int,
  skillCount: Int = 0,
  mcpCount: Int = 0,
  modelInitializing: Boolean,
  @StringRes textFieldPlaceHolderRes: Int,
  onValueChanged: (String) -> Unit,
  onSendMessage: (List<ChatMessage>) -> Unit,
  modelPreparing: Boolean = false,
  onOpenPromptTemplatesClicked: () -> Unit = {},
  onStopButtonClicked: () -> Unit = {},
  onSetAudioRecorderVisible: (visible: Boolean) -> Unit = {},
  onAmplitudeChanged: (Int) -> Unit,
  onSkillsClicked: () -> Unit = {},
  onMcpClicked: () -> Unit = {},
  onPickedImagesChanged: (List<Bitmap>) -> Unit = {},
  onPickedAudioClipsChanged: (List<AudioClip>) -> Unit = {},
  showPromptTemplatesInMenu: Boolean = false,
  showSkillsPicker: Boolean = false,
  showMcpPicker: Boolean = false,
  showImagePicker: Boolean = false,
  showAudioPicker: Boolean = false,
  showStopButtonWhenInProgress: Boolean = false,
  onImageLimitExceeded: () -> Unit = {},
  onModelNotSupportImage: () -> Unit = {},
  onModelNotSupportAudio: () -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val scope = rememberCoroutineScope()
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  var showAddContentMenu by remember { mutableStateOf(false) }
  var showTextInputHistorySheet by remember { mutableStateOf(false) }
  var showCameraCaptureBottomSheet by remember { mutableStateOf(false) }
  val cameraCaptureSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var showAudioRecorder by remember { mutableStateOf(false) }
  val audioRecorderSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var pickedImages by remember { mutableStateOf<List<Bitmap>>(listOf()) }
  var pickedAudioClips by remember { mutableStateOf<List<AudioClip>>(listOf()) }
  var pickedFiles by remember { mutableStateOf<List<ChatMessageFile>>(listOf()) }
  var hasFrontCamera by remember { mutableStateOf(false) }
  val sensorObserver = remember { SensorObserver(context) }
  var showEditor by remember { mutableStateOf(false) }

  val updatePickedImages: (List<Bitmap>) -> Unit = { bitmaps ->
    val isAiCore = modelManagerUiState.selectedModel.runtimeType == RuntimeType.AICORE
    var limit = MAX_IMAGE_COUNT
    if (isAiCore) {
      limit = MAX_IMAGE_COUNT_AI_CORE
    }
    val maxAllowedForThisMessage = (limit - imageCount).coerceAtLeast(0)

    val combinedSize = pickedImages.size + bitmaps.size
    val withinLimit = combinedSize <= maxAllowedForThisMessage

    pickedImages =
      if (withinLimit) {
        pickedImages + bitmaps
      } else {
        if (isAiCore) {
          scope.launch(Dispatchers.Main) { onImageLimitExceeded() }
        }
        (pickedImages + bitmaps).take(maxAllowedForThisMessage)
      }
  }

  val updatePickedAudioClips: (List<AudioClip>) -> Unit = { audioDataList ->
    val maxAllowedForThisMessage = (MAX_AUDIO_CLIP_COUNT - audioClipMessageCount).coerceAtLeast(0)

    val combinedSize = pickedAudioClips.size + audioDataList.size
    val withinLimit = combinedSize <= maxAllowedForThisMessage

    pickedAudioClips =
      if (withinLimit) {
        pickedAudioClips + audioDataList
      } else {
        (pickedAudioClips + audioDataList).take(maxAllowedForThisMessage)
      }
  }

  LaunchedEffect(Unit) { checkFrontCamera(context = context, callback = { hasFrontCamera = it }) }

  LaunchedEffect(pickedImages) { onPickedImagesChanged(pickedImages) }

  LaunchedEffect(pickedAudioClips) { onPickedAudioClipsChanged(pickedAudioClips) }

  // Permission request when taking picture.
  val takePicturePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      permissionGranted ->
      if (permissionGranted) {
        showAddContentMenu = false
        showCameraCaptureBottomSheet = true
      }
    }

  val handleClickRecordAudioClip = {
    showAddContentMenu = false
    showAudioRecorder = true
    onSetAudioRecorderVisible(true)
  }

  // Permission request when recording audio clips.
  val recordAudioClipsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      permissionGranted ->
      if (permissionGranted) {
        handleClickRecordAudioClip()
      }
    }

  // Registers a photo picker activity launcher in single-select mode.
  val pickMedia =
    rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
      // Callback is invoked after the user selects media items or closes the
      // photo picker.
      if (uris.isNotEmpty()) {
        scope.launch(Dispatchers.IO) {
          handleImagesSelected(
            context = context,
            uris = uris,
            onImagesSelected = { bitmaps -> updatePickedImages(bitmaps) },
          )
        }
      }
    }

  val pickWav =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
      if (result.resultCode == android.app.Activity.RESULT_OK) {
        result.data?.data?.let { uri ->
          Log.d(TAG, "Picked wav file: $uri")
          scope.launch(Dispatchers.IO) {
            handleAudioWavSelected(
              context = context,
              uri = uri,
              onAudioSelected = { audioClip ->
                updatePickedAudioClips(
                  listOf(
                    AudioClip(audioData = audioClip.audioData, sampleRate = audioClip.sampleRate)
                  )
                )
              },
            )
          }
        }
      } else {
        Log.d(TAG, "Wav picking cancelled.")
      }
    }

  val pickFile =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch(Dispatchers.IO) {
          try {
            val fileName = getFileNameFromUri(context, uri) ?: "file"
            val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            
            scope.launch(Dispatchers.Main) {
                pickedFiles = pickedFiles + ChatMessageFile(
                    fileName = fileName,
                    mimeType = mimeType,
                    uri = uri,
                    side = ChatSide.USER
                )
            }
          } catch (e: Exception) {
            Log.e(TAG, "Failed to read file", e)
          }
        }
      }
    }

  DisposableEffect(lifecycleOwner) {
    lifecycleOwner.lifecycle.addObserver(sensorObserver)
    onDispose { lifecycleOwner.lifecycle.removeObserver(sensorObserver) }
  }

  Column {
    // A preview panel for the selected images, audio clips and files.
    if (pickedImages.isNotEmpty() || pickedAudioClips.isNotEmpty() || pickedFiles.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Spacer(modifier = Modifier.width(16.dp))

        for (image in pickedImages) {
          Box(contentAlignment = Alignment.TopEnd) {
            Image(
              bitmap = image.asImageBitmap(),
              contentDescription = stringResource(R.string.cd_image_thumbnail),
              modifier =
                Modifier.height(80.dp)
                  .shadow(2.dp, shape = RoundedCornerShape(8.dp))
                  .clip(RoundedCornerShape(8.dp))
                  .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
            )
            MediaPanelCloseButton { pickedImages = pickedImages.filter { image != it } }
          }
        }

        for ((index, audioClip) in pickedAudioClips.withIndex()) {
          Box(contentAlignment = Alignment.TopEnd) {
            Box(
              modifier =
                Modifier.shadow(2.dp, shape = RoundedCornerShape(8.dp))
                  .clip(RoundedCornerShape(8.dp))
                  .background(MaterialTheme.colorScheme.surface)
                  .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            ) {
              AudioPlaybackPanel(
                audioData = audioClip.audioData,
                sampleRate = audioClip.sampleRate,
                isRecording = false,
                modifier = Modifier.padding(end = 16.dp),
              )
            }
            MediaPanelCloseButton {
              pickedAudioClips = pickedAudioClips.filterIndexed { curIndex, curAudioData ->
                curIndex != index
              }
            }
          }
        }

        for (file in pickedFiles) {
          Box(contentAlignment = Alignment.TopEnd) {
            Box(
              modifier =
                Modifier.height(80.dp)
                  .widthIn(min = 120.dp)
                  .shadow(2.dp, shape = RoundedCornerShape(8.dp))
                  .clip(RoundedCornerShape(8.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant)
                  .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                  .padding(12.dp),
              contentAlignment = Alignment.Center
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (file.mimeType == "application/pdf") Icons.Rounded.PictureAsPdf else Icons.Rounded.Article,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    file.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
              }
            }
            MediaPanelCloseButton { pickedFiles = pickedFiles.filter { it != file } }
          }
        }

        Spacer(modifier = Modifier.width(16.dp))
      }
    }

    Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 38.dp)) {
      AnimatedContent(targetState = showAudioRecorder) { curShowAudioRecorder ->
        when (curShowAudioRecorder) {
          // Input
          false -> {
            if (showEditor) {
              ModalBottomSheet(
                onDismissRequest = { showEditor = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                  Box(
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    IconButton(
                        onClick = { showEditor = false },
                        modifier = Modifier.align(if (isRtl) Alignment.CenterEnd else Alignment.CenterStart)
                    ) {
                      Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                    }
                    Text(
                      if (isRtl) "ویرایشگر متن" else "Text Editor",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.align(Alignment.Center)
                    )
                  }
                  val cdPromptInput = stringResource(R.string.cd_prompt_input_text_field)
                  TextField(
                    value = curMessage,
                    onValueChange = onValueChanged,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 400.dp).semantics { contentDescription = cdPromptInput },
                    placeholder = {
                      Text(
                        stringResource(textFieldPlaceHolderRes),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
                        style = bodyLargeNarrow.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                      )
                    },
                    colors = TextFieldDefaults.colors(
                      focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                      focusedIndicatorColor = Color.Transparent,
                      unfocusedIndicatorColor = Color.Transparent,
                    ),
                    textStyle = bodyLargeNarrow.copy(
                      textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
                      color = MaterialTheme.colorScheme.onSurface
                    ),
                    minLines = 5,
                    maxLines = 15
                  )
                }
              }
            }

            // Always render normal input mode
            Box(
              modifier =
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                  .fillMaxWidth()
                  .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
                  .border(1.5.dp, getCartoonOutlineColor(), RoundedCornerShape(24.dp))
                  .padding(8.dp)
            ) {
              Column {
                // Top row for "+" and other icons
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                      onClick = { showAddContentMenu = true },
                      modifier = Modifier.size(32.dp)
                    ) {
                      Icon(
                        Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_add_content_icon),
                        tint = MaterialTheme.colorScheme.onSurface
                      )
                    }
                    
                    // Dropdown menu for adding content
                    AddContentMenu(
                      expanded = showAddContentMenu,
                      onDismissRequest = { showAddContentMenu = false },
                      showImagePicker = showImagePicker,
                      showAudioPicker = showAudioPicker,
                      onCameraClicked = {
                        showAddContentMenu = false
                        showCameraCaptureBottomSheet = true
                      },
                      onGalleryClicked = {
                        showAddContentMenu = false
                        pickMedia.launch(
                          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                      },
                      onAudioClicked = {
                        showAddContentMenu = false
                        showAudioRecorder = true
                      },
                      onPickWavClicked = {
                        showAddContentMenu = false
                        val intent =
                          Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "audio/wav"
                            val mimeTypes = arrayOf("audio/wav", "audio/x-wav")
                            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
                              .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                          }
                        pickWav.launch(intent)
                      },
                      onPickFileClicked = {
                        showAddContentMenu = false
                        pickFile.launch(arrayOf("text/plain"))
                      },
                      isImageSupported = modelManagerUiState.selectedModel.llmSupportImage,
                      isAudioSupported = modelManagerUiState.selectedModel.llmSupportAudio,
                      imageCount = imageCount,
                      pickedImagesCount = pickedImages.size,
                      audioClipMessageCount = audioClipMessageCount,
                      pickedAudioClipsCount = pickedAudioClips.size,
                      onModelNotSupportImage = onModelNotSupportImage,
                      onModelNotSupportAudio = onModelNotSupportAudio,
                      onImageLimitExceeded = onImageLimitExceeded,
                      isImageLimitExceededForAiCore = modelManagerUiState.selectedModel.runtimeType == RuntimeType.AICORE && (imageCount + pickedImages.size) >= MAX_IMAGE_COUNT_AI_CORE,
                      context = context,
                      takePicturePermissionLauncher = takePicturePermissionLauncher,
                      recordAudioClipsPermissionLauncher = recordAudioClipsPermissionLauncher,
                      handleClickRecordAudioClip = { handleClickRecordAudioClip() }
                    )
                  }

                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (showSkillsPicker) {
                      IconButton(onClick = onSkillsClicked, modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                          Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = stringResource(R.string.skills),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                          )
                          if (skillCount > 0) {
                            Badge(
                              modifier = Modifier.size(12.dp),
                              containerColor = MaterialTheme.colorScheme.primary
                            ) {
                              Text(text = skillCount.toString(), fontSize = 8.sp)
                            }
                          }
                        }
                      }
                    }

                    if (showMcpPicker) {
                      IconButton(onClick = onMcpClicked, modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                          Icon(
                            imageVector = Icons.Rounded.SettingsEthernet,
                            contentDescription = stringResource(R.string.mcp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                          )
                          if (mcpCount > 0) {
                            Badge(
                              modifier = Modifier.size(12.dp),
                              containerColor = MaterialTheme.colorScheme.primary
                            ) {
                              Text(text = mcpCount.toString(), fontSize = 8.sp)
                            }
                          }
                        }
                      }
                    }
                    
                    IconButton(onClick = { showTextInputHistorySheet = true }, modifier = Modifier.size(32.dp)) {
                      Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.cd_show_history),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                      )
                    }
                  }
                }

                // Text Field (Compact BasicTextField to halve the height and auto-expand)
                val cdPromptInput = stringResource(R.string.cd_prompt_input_text_field)
                androidx.compose.foundation.text.BasicTextField(
                  value = curMessage,
                  onValueChange = onValueChanged,
                  maxLines = 4,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 4.dp)
                    .heightIn(max = 100.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .semantics { contentDescription = cdPromptInput },
                  textStyle = bodyLargeNarrow.copy(
                    textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
                    color = MaterialTheme.colorScheme.onSurface
                  ),
                  cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                  decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                      if (curMessage.isEmpty()) {
                        Text(
                          stringResource(textFieldPlaceHolderRes),
                          modifier = Modifier.fillMaxWidth(),
                          textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
                          style = bodyLargeNarrow.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                      }
                      innerTextField()
                    }
                  }
                )

                // Bottom row: Send button and Text Editor button
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.End,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  if (curMessage.split('\n').size > 3 || curMessage.length > 120) {
                    IconButton(onClick = { showEditor = true }, modifier = Modifier.size(40.dp)) {
                      Icon(
                        imageVector = Icons.Rounded.Article,
                        contentDescription = "Open Editor",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                      )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                  }

                  if (inProgress && showStopButtonWhenInProgress) {
                    IconButton(
                      onClick = onStopButtonClicked,
                      modifier = Modifier.size(40.dp).border(1.dp, getCartoonOutlineColor(), CircleShape)
                    ) {
                      Icon(Icons.Rounded.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                    }
                  } else {
                    val isModelSelected = modelManagerUiState.selectedModel.name != "empty"
                    IconButton(
                      enabled = isModelSelected && !inProgress && !isResettingSession && (curMessage.isNotEmpty() || pickedAudioClips.isNotEmpty() || pickedFiles.isNotEmpty()),
                      onClick = {
                        val message = curMessage.trim()
                        onSendMessage(createMessagesToSend(pickedImages, pickedAudioClips, pickedFiles, message))
                        pickedImages = listOf()
                        pickedAudioClips = listOf()
                        pickedFiles = listOf()
                      },
                      modifier = Modifier.size(40.dp),
                      colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                      )
                    ) {
                      Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_prompt_icon),
                        modifier = Modifier
                          .size(24.dp)
                          .offset(x = if (isRtl) (-1).dp else 1.dp)
                          .graphicsLayer { rotationZ = if (isRtl) 180f else 0f }
                      )
                    }
                  }
                }
              }
            }
          }

          // Audio recorder.
          true ->
            AudioRecorderPanel(
              task = task,
              onSendAudioClip = { audioData ->
                scope.launch {
                  updatePickedAudioClips(
                    listOf(AudioClip(audioData = audioData, sampleRate = SAMPLE_RATE))
                  )
                  audioRecorderSheetState.hide()
                  showAudioRecorder = false
                  onSetAudioRecorderVisible(false)
                }
              },
              onAmplitudeChanged = onAmplitudeChanged,
              onClose = {
                showAudioRecorder = false
                onSetAudioRecorderVisible(false)
              },
            )
        }
      }
    }
  }

  // A bottom sheet to show the text input history to pick from.
  if (showTextInputHistorySheet) {
    TextInputHistorySheet(
      history = modelManagerUiState.textInputHistory,
      onDismissed = { showTextInputHistorySheet = false },
      onHistoryItemClicked = { item ->
        onSendMessage(
          createMessagesToSend(
            pickedImages = pickedImages,
            audioClips = pickedAudioClips,
            pickedFiles = pickedFiles,
            text = item,
          )
        )
        pickedImages = listOf()
        pickedAudioClips = listOf()
        pickedFiles = listOf()
        modelManagerViewModel.promoteTextInputHistoryItem(item)
      },
      onHistoryItemDeleted = { item -> modelManagerViewModel.deleteTextInputHistory(item) },
      onHistoryItemsDeleteAll = { modelManagerViewModel.clearTextInputHistory() },
    )
  }

  if (showCameraCaptureBottomSheet) {
    ModalBottomSheet(
      sheetState = cameraCaptureSheetState,
      onDismissRequest = { showCameraCaptureBottomSheet = false },
    ) {
      val lifecycleOwner = LocalLifecycleOwner.current
      val previewUseCase = remember { androidx.camera.core.Preview.Builder().build() }
      val imageCaptureUseCase = remember {
        // Try to limit the image size.
        val preferredSize = Size(512, 512)
        val resolutionStrategy =
          ResolutionStrategy(
            preferredSize,
            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
          )
        val resolutionSelector =
          ResolutionSelector.Builder()
            .setResolutionStrategy(resolutionStrategy)
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()

        ImageCapture.Builder().setResolutionSelector(resolutionSelector).build()
      }
      var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
      var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
      val localContext = LocalContext.current
      var cameraSide by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
      val executor = remember { Executors.newSingleThreadExecutor() }

      fun rebindCameraProvider() {
        cameraProvider?.let { cameraProvider ->
          val cameraSelector = CameraSelector.Builder().requireLensFacing(cameraSide).build()
          try {
            cameraProvider.unbindAll()
            val camera =
              cameraProvider.bindToLifecycle(
                lifecycleOwner = lifecycleOwner,
                cameraSelector = cameraSelector,
                previewUseCase,
                imageCaptureUseCase,
              )
            cameraControl = camera.cameraControl
          } catch (e: Exception) {
            Log.d(TAG, "Failed to bind camera", e)
          }
        }
      }

      LaunchedEffect(Unit) {
        cameraProvider = ProcessCameraProvider.awaitInstance(localContext)
        rebindCameraProvider()
      }

      LaunchedEffect(cameraSide) { rebindCameraProvider() }

      DisposableEffect(Unit) { // Or key on lifecycleOwner if it makes more sense
        onDispose {
          cameraProvider?.unbindAll() // Unbind all use cases from the camera provider
          if (!executor.isShutdown) {
            executor.shutdown() // Shut down the executor service
          }
        }
      }

      Box(modifier = Modifier.fillMaxSize()) {
        // PreviewView for the camera feed.
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { ctx ->
            PreviewView(ctx).also {
              previewUseCase.surfaceProvider = it.surfaceProvider
              rebindCameraProvider()
            }
          },
        )

        // Close button.
        IconButton(
          onClick = {
            scope.launch {
              cameraCaptureSheetState.hide()
              showCameraCaptureBottomSheet = false
            }
          },
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
          modifier = Modifier.offset(x = (-8).dp, y = 8.dp).align(Alignment.TopEnd),
        ) {
          Icon(
            Icons.Rounded.Close,
            contentDescription = stringResource(R.string.cd_close_icon),
            tint = MaterialTheme.colorScheme.primary,
          )
        }

        // Button that triggers the image capture process
        IconButton(
          colors =
            IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .padding(bottom = 32.dp)
              .size(size = 64.dp)
              .border(width = 2.dp, color = MaterialTheme.colorScheme.onPrimary, CircleShape),
          onClick = {
            val callback =
              object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                  try {
                    var bitmap = image.toBitmap()
                    val rotation = sensorObserver.currentRotation + image.imageInfo.rotationDegrees
                    bitmap =
                      if (rotation != 0) {
                        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                      } else bitmap
                    bitmap = resizeBitmap(originalBitmap = bitmap)
                    updatePickedImages(listOf(bitmap))
                  } catch (e: Exception) {
                    Log.e(TAG, "Failed to process image", e)
                  } finally {
                    image.close()
                    scope.launch {
                      cameraCaptureSheetState.hide()
                      showCameraCaptureBottomSheet = false
                    }
                  }
                }
              }
            imageCaptureUseCase.takePicture(executor, callback)
          },
        ) {
          Icon(
            Icons.Rounded.PhotoCamera,
            contentDescription = stringResource(R.string.cd_camera_shutter_icon),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(36.dp),
          )
        }

        // Button that toggles the front and back camera.
        if (hasFrontCamera) {
          IconButton(
            colors =
              IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
              ),
            modifier =
              Modifier.align(Alignment.BottomEnd).padding(bottom = 40.dp, end = 32.dp).size(48.dp),
            onClick = {
              cameraSide =
                when (cameraSide) {
                  CameraSelector.LENS_FACING_BACK -> CameraSelector.LENS_FACING_FRONT
                  else -> CameraSelector.LENS_FACING_BACK
                }
            },
          ) {
            Icon(
              Icons.Rounded.FlipCameraAndroid,
              contentDescription = stringResource(R.string.cd_toggle_front_back_camera_icon),
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(24.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MediaPanelCloseButton(onClicked: () -> Unit) {
  Box(
    modifier =
      Modifier.offset(x = 10.dp, y = (-10).dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surface)
        .border((1.5).dp, MaterialTheme.colorScheme.outline, CircleShape)
        .clickable { onClicked() }
  ) {
    Icon(
      Icons.Rounded.Close,
      contentDescription = stringResource(R.string.cd_delete_icon),
      modifier = Modifier.padding(3.dp).size(16.dp),
    )
  }
}

private fun handleImagesSelected(
  context: Context,
  uris: List<Uri>,
  onImagesSelected: (List<Bitmap>) -> Unit,
) {
  val images: MutableList<Bitmap> = mutableListOf()
  for (uri in uris) {
    val bitmap: Bitmap? =
      try {
        val inputStream =
          if (uri.scheme == null || uri.scheme == "file") {
            FileInputStream(uri.path ?: "")
          } else {
            context.contentResolver.openInputStream(uri)
          }
        if (inputStream != null) {
          // Read the EXIF metadata from the picture and rotate it correctly.
          val exif = ExifInterface(inputStream)
          val orientation =
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
          // You MUST close the first input stream before opening another one on the same URI.
          inputStream.close()

          // The let block will now return the rotated bitmap
          decodeSampledBitmapFromUri(context, uri, 1024, 1024)?.let { originalBitmap ->
            rotateBitmap(bitmap = originalBitmap, orientation = orientation)
          }
        } else {
          null
        }
      } catch (e: Exception) {
        e.printStackTrace()
        null
      }
    if (bitmap != null) {
      images.add(bitmap)
    }
  }
  if (images.isNotEmpty()) {
    onImagesSelected(images)
  }
}

private fun handleAudioWavSelected(
  context: Context,
  uri: Uri,
  onAudioSelected: (AudioClip) -> Unit,
) {
  convertWavToMonoWithMaxSeconds(context = context, stereoUri = uri)?.let { audioClip ->
    onAudioSelected(audioClip)
  }
}

/**
 * Resizes a given Bitmap to fit within a square of a specified size, while maintaining its original
 * aspect ratio.
 */
private fun resizeBitmap(originalBitmap: Bitmap, size: Int = 1024): Bitmap {
  val originalWidth = originalBitmap.width
  val originalHeight = originalBitmap.height

  // Return the original bitmap if it's already within the specified size.
  if (originalWidth <= size && originalHeight <= size) {
    return originalBitmap
  }

  val aspectRatio: Float = originalWidth.toFloat() / originalHeight.toFloat()
  val newWidth: Int
  val newHeight: Int

  if (aspectRatio > 1) {
    // Landscape or square orientation
    newWidth = size
    newHeight = (size / aspectRatio).toInt()
  } else {
    // Portrait orientation
    newHeight = size
    newWidth = (size * aspectRatio).toInt()
  }

  Log.d(TAG, "Resizing image from $originalWidth x $originalHeight to $newWidth x $newHeight")

  // Create a new scaled bitmap using the calculated dimensions
  return originalBitmap.scale(newWidth, newHeight)
}

private fun getFileNameFromUri(context: Context, uri: Uri): String? {
  var result: String? = null
  if (uri.scheme == "content") {
    val cursor = context.contentResolver.query(uri, null, null, null, null)
    try {
      if (cursor != null && cursor.moveToFirst()) {
        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (index != -1) {
            result = cursor.getString(index)
        }
      }
    } finally {
      cursor?.close()
    }
  }
  if (result == null) {
    result = uri.path
    val cut = result?.lastIndexOf('/') ?: -1
    if (cut != -1) {
      result = result?.substring(cut + 1)
    }
  }
  return result
}

private fun checkFrontCamera(context: Context, callback: (Boolean) -> Unit) {
  val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
  cameraProviderFuture.addListener(
    {
      val cameraProvider = cameraProviderFuture.get()
      try {
        // Attempt to select the default front camera
        val hasFront = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        callback(hasFront)
      } catch (e: Exception) {
        e.printStackTrace()
        callback(false)
      }
    },
    ContextCompat.getMainExecutor(context),
  )
}

private fun createMessagesToSend(
  pickedImages: List<Bitmap>,
  audioClips: List<AudioClip>,
  pickedFiles: List<ChatMessageFile>,
  text: String,
): List<ChatMessage> {
  val messages: MutableList<ChatMessage> = mutableListOf()

  // Add image message.
  if (pickedImages.isNotEmpty()) {
    // Cap the number of image messages.
    var curPickedImages = pickedImages.toList()
    if (curPickedImages.size > MAX_IMAGE_COUNT) {
      curPickedImages = curPickedImages.subList(fromIndex = 0, toIndex = MAX_IMAGE_COUNT)
    }
    messages.add(
      ChatMessageImage(
        bitmaps = curPickedImages,
        imageBitMaps = curPickedImages.map { it.asImageBitmap() },
        side = ChatSide.USER,
      )
    )
  }

  // Add audio messages.
  var audioMessages: MutableList<ChatMessageAudioClip> = mutableListOf()
  if (audioClips.isNotEmpty()) {
    for (audioClip in audioClips) {
      audioMessages.add(
        ChatMessageAudioClip(
          audioData = audioClip.audioData,
          sampleRate = audioClip.sampleRate,
          side = ChatSide.USER,
        )
      )
    }
  }
  // Cap the number of audio messages.
  if (audioMessages.size > MAX_AUDIO_CLIP_COUNT) {
    audioMessages = audioMessages.subList(fromIndex = 0, toIndex = MAX_AUDIO_CLIP_COUNT)
  }
  messages.addAll(audioMessages)

  // Add file messages.
  messages.addAll(pickedFiles)

  if (text.isNotEmpty()) {
    messages.add(ChatMessageText(content = text, side = ChatSide.USER))
  }

  return messages
}

@Composable
private fun AddContentMenu(
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  showImagePicker: Boolean,
  showAudioPicker: Boolean,
  onCameraClicked: () -> Unit,
  onGalleryClicked: () -> Unit,
  onAudioClicked: () -> Unit,
  onPickWavClicked: () -> Unit,
  onPickFileClicked: () -> Unit,
  isImageSupported: Boolean,
  isAudioSupported: Boolean,
  imageCount: Int,
  pickedImagesCount: Int,
  audioClipMessageCount: Int,
  pickedAudioClipsCount: Int,
  onModelNotSupportImage: () -> Unit,
  onModelNotSupportAudio: () -> Unit,
  onImageLimitExceeded: () -> Unit,
  isImageLimitExceededForAiCore: Boolean,
  context: Context,
  takePicturePermissionLauncher: androidx.activity.result.ActivityResultLauncher<String>,
  recordAudioClipsPermissionLauncher: androidx.activity.result.ActivityResultLauncher<String>,
  handleClickRecordAudioClip: () -> Unit,
) {
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    shape = RoundedCornerShape(24.dp),
    containerColor = MaterialTheme.colorScheme.surface,
    shadowElevation = 0.dp,
    border = BorderStroke(1.5.dp, getCartoonOutlineColor()),
  ) {
    // Image Section
    if (showImagePicker || true) { // Always show, but maybe disabled
      val enableAddImageMenuItems = (imageCount + pickedImagesCount) < MAX_IMAGE_COUNT
      val isSupported = isImageSupported
      
      DropdownMenuItem(
        text = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
                Icons.Rounded.PhotoCamera, 
                contentDescription = null, 
                tint = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(24.dp)
            )
            Text(
                stringResource(R.string.take_a_picture), 
                fontWeight = FontWeight.Bold,
                color = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
          }
        },
        enabled = enableAddImageMenuItems,
        onClick = {
          if (!isSupported) {
            onModelNotSupportImage()
            onDismissRequest()
            return@DropdownMenuItem
          }
          if (isImageLimitExceededForAiCore) {
            onImageLimitExceeded()
            onDismissRequest()
            return@DropdownMenuItem
          }
          when (PackageManager.PERMISSION_GRANTED) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) -> {
              onCameraClicked()
            }
            else -> {
              takePicturePermissionLauncher.launch(Manifest.permission.CAMERA)
            }
          }
        },
      )

      DropdownMenuItem(
        text = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
                Icons.Rounded.Photo, 
                contentDescription = null, 
                tint = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(24.dp)
            )
            Text(
                stringResource(R.string.pick_from_album), 
                fontWeight = FontWeight.Bold,
                color = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
          }
        },
        enabled = enableAddImageMenuItems,
        onClick = {
          if (!isSupported) {
            onModelNotSupportImage()
            onDismissRequest()
            return@DropdownMenuItem
          }
          if (isImageLimitExceededForAiCore) {
            onImageLimitExceeded()
            onDismissRequest()
            return@DropdownMenuItem
          }
          onGalleryClicked()
        },
      )
      
      HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }

    // Audio Section
    if (showAudioPicker || true) {
      val enableRecordAudioClipMenuItems = (audioClipMessageCount + pickedAudioClipsCount) < MAX_AUDIO_CLIP_COUNT
      val isSupported = isAudioSupported
      
      DropdownMenuItem(
        text = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
                Icons.Rounded.Mic, 
                contentDescription = null, 
                tint = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(24.dp)
            )
            Text(
                stringResource(R.string.record_audio_clip), 
                fontWeight = FontWeight.Bold,
                color = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
          }
        },
        enabled = enableRecordAudioClipMenuItems,
        onClick = {
          if (!isSupported) {
            onModelNotSupportAudio()
            onDismissRequest()
            return@DropdownMenuItem
          }
          when (PackageManager.PERMISSION_GRANTED) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) -> {
              handleClickRecordAudioClip()
            }
            else -> {
              recordAudioClipsPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
          }
        },
      )

      DropdownMenuItem(
        text = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
                Icons.Rounded.AudioFile, 
                contentDescription = null, 
                tint = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(24.dp)
            )
            Text(
                stringResource(R.string.pick_wav_file), 
                fontWeight = FontWeight.Bold,
                color = if (isSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
          }
        },
        enabled = enableRecordAudioClipMenuItems,
        onClick = {
          if (!isSupported) {
            onModelNotSupportAudio()
            onDismissRequest()
            return@DropdownMenuItem
          }
          onPickWavClicked()
        },
      )
      
      HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }

    // File attachment.
    DropdownMenuItem(
      text = {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
              Icons.Rounded.AttachFile, 
              contentDescription = null, 
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(24.dp)
          )
          Text(
              stringResource(R.string.cd_pick_file), 
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface
          )
        }
      },
      onClick = {
        onPickFileClicked()
      },
    )
  }
}

/**
 * A private class that acts as a LifecycleObserver to monitor sensor events for a device's
 * orientation, specifically using the accelerometer.
 *
 * This observer registers for accelerometer events in `onResume` and unregisters in `onPause` to
 * conserve battery and resources. It calculates the device's rotation (0, 90, 180, -90) by checking
 * if the acceleration on the X or Y axis exceeds a threshold of 7.0 m/s^2, which corresponds to
 * gravity's pull when the device is held in a cardinal direction. A 'dead zone' is used to prevent
 * the rotation from "chattering" when the device is held at an angle between the cardinal
 * directions.
 */
private class SensorObserver(context: Context) : DefaultLifecycleObserver, SensorEventListener {
  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  var currentRotation = 0

  override fun onResume(owner: LifecycleOwner) {
    super.onResume(owner)
    accelerometer?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
    }
  }

  override fun onPause(owner: LifecycleOwner) {
    super.onPause(owner)
    sensorManager.unregisterListener(this)
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
      val x = event.values[0]
      val y = event.values[1]

      // When the phone is on its side, gravity acts primarily along the x-axis.
      // When the phone is upright, gravity acts primarily along the y-axis.
      val newOrientation =
        when {
          x < -7.0 -> 90
          x > 7.0 -> -90
          y < -7.0 -> 180
          y > 7.0 -> 0
          else -> currentRotation // Keep the last known orientation
        }

      if (newOrientation != currentRotation) {
        currentRotation = newOrientation
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}


