package com.simorgh.ui.modelmanager

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.simorgh.R
import com.simorgh.common.isPixel10
import com.simorgh.data.Accelerator
import com.simorgh.data.BooleanSwitchConfig
import com.simorgh.data.Config
import com.simorgh.data.ConfigKey
import com.simorgh.data.ConfigKeys
import com.simorgh.data.DEFAULT_MAX_TOKEN
import com.simorgh.data.DEFAULT_TEMPERATURE
import com.simorgh.data.DEFAULT_TOPK
import com.simorgh.data.DEFAULT_TOPP
import com.simorgh.data.IMPORTS_DIR
import com.simorgh.data.LabelConfig
import com.simorgh.data.NumberSliderConfig
import com.simorgh.data.SegmentedButtonConfig
import com.simorgh.data.ValueType
import com.simorgh.data.convertValueToTargetType
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.simorgh.ui.common.getCartoonOutlineColor
import com.simorgh.ui.theme.SimorghOrange
import com.simorgh.proto.ImportedModel
import com.simorgh.proto.LlmConfig
import com.simorgh.ui.common.ConfigEditorsPanel
import com.simorgh.ui.common.ensureValidFileName
import com.simorgh.ui.common.humanReadableSize
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AGModelImportDialog"

private val SUPPORTED_ACCELERATORS: List<Accelerator> =
  if (isPixel10()) {
    listOf(Accelerator.CPU, Accelerator.NPU)
  } else {
    listOf(Accelerator.CPU, Accelerator.GPU, Accelerator.NPU)
  }

private val IMPORT_CONFIGS_LLM: List<Config> =
  listOf(
    LabelConfig(key = ConfigKeys.NAME),
    LabelConfig(key = ConfigKeys.MODEL_TYPE),
    NumberSliderConfig(
      key = ConfigKeys.DEFAULT_MAX_TOKENS,
      sliderMin = 100f,
      sliderMax = 4096f,
      defaultValue = DEFAULT_MAX_TOKEN.toFloat(),
      valueType = ValueType.INT,
    ),
    NumberSliderConfig(
      key = ConfigKeys.DEFAULT_TOPK,
      sliderMin = 1f,
      sliderMax = 100f,
      defaultValue = DEFAULT_TOPK.toFloat(),
      valueType = ValueType.INT,
    ),
    NumberSliderConfig(
      key = ConfigKeys.DEFAULT_TOPP,
      sliderMin = 0.0f,
      sliderMax = 1.0f,
      defaultValue = DEFAULT_TOPP,
      valueType = ValueType.FLOAT,
    ),
    NumberSliderConfig(
      key = ConfigKeys.DEFAULT_TEMPERATURE,
      sliderMin = 0.0f,
      sliderMax = 2.0f,
      defaultValue = DEFAULT_TEMPERATURE,
      valueType = ValueType.FLOAT,
    ),
    BooleanSwitchConfig(key = ConfigKeys.SUPPORT_IMAGE, defaultValue = false),
    BooleanSwitchConfig(key = ConfigKeys.SUPPORT_AUDIO, defaultValue = false),
    BooleanSwitchConfig(key = ConfigKeys.SUPPORT_TRANSLATION, defaultValue = false),
    BooleanSwitchConfig(key = ConfigKeys.SUPPORT_ENGLISH_ONLY, defaultValue = false),
    LabelConfig(key = ConfigKeys.DESCRIPTION),
    LabelConfig(key = ConfigKeys.TAGS),
    SegmentedButtonConfig(
      key = ConfigKeys.COMPATIBLE_ACCELERATORS,
      defaultValue = SUPPORTED_ACCELERATORS[0].label,
      options = SUPPORTED_ACCELERATORS.map { it.label },
      allowMultiple = true,
    ),
  )

@Composable
fun ModelImportDialog(
  uri: Uri,
  onDismiss: () -> Unit,
  onDone: (ImportedModel) -> Unit,
  defaultValues: Map<ConfigKey, Any> = emptyMap(),
) {
  val context = LocalContext.current
  val info = remember { getFileSizeAndDisplayNameFromUri(context = context, uri = uri) }
  var fileSize by remember { mutableLongStateOf(info.first) }
  val fileName by remember { mutableStateOf(ensureValidFileName(info.second)) }

  LaunchedEffect(uri) {
    if (uri.scheme == "http" || uri.scheme == "https") {
      kotlinx.coroutines.withContext(Dispatchers.IO) {
        // Get the file size from the download url. Headers only: the old
        // probe had no timeouts (a half-open connection hung this IO work
        // forever) and then opened the input stream just to close it,
        // which starts downloading the model body -- potentially gigabytes
        // on a metered connection -- for a size check. HEAD first, with a
        // headers-only GET fallback for servers that reject HEAD or omit
        // Content-Length on it; disconnect() without reading the body.
        val downloadUrl = getDownloadUrl(uri)
        for (method in listOf("HEAD", "GET")) {
          var connection: HttpURLConnection? = null
          try {
            connection = URL(downloadUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.requestMethod = method
            connection.instanceFollowRedirects = true
            val code = connection.responseCode
            val size = connection.contentLengthLong
            if (code in 200..299 && size > 0) {
              fileSize = size
              break
            }
          } catch (e: Exception) {
            e.printStackTrace()
          } finally {
            connection?.disconnect()
          }
        }
      }
    }
  }

  val initialValues: Map<String, Any> = remember {
    mutableMapOf<String, Any>().apply {
      for (config in IMPORT_CONFIGS_LLM) {
        put(config.key.label, config.defaultValue)
      }
      put(ConfigKeys.NAME.label, fileName)
      // TODO: support other types.
      put(ConfigKeys.MODEL_TYPE.label, "LLM")

      for ((key, value) in defaultValues) {
        put(key.label, value)
      }
    }
  }
  val values: SnapshotStateMap<String, Any> = remember {
    mutableStateMapOf<String, Any>().apply { putAll(initialValues) }
  }
  
  val predefinedTags = listOf("سبک", "سنگین", "کدنویسی", "چند زبانه", "ترجمه", "بینایی", "شنوایی", "ابزار محور")
  var selectedTags by remember { mutableStateOf(setOf<String>()) }
  var customTagInput by remember { mutableStateOf("") }
  val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

  val interactionSource = remember { MutableInteractionSource() }

  Dialog(onDismissRequest = onDismiss) {
    val focusManager = LocalFocusManager.current
    Card(
      modifier =
        Modifier.fillMaxWidth().clickable(
          interactionSource = interactionSource,
          indication = null, // Disable the ripple effect
        ) {
          focusManager.clearFocus()
        },
      shape = RoundedCornerShape(16.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Title.
        Text(
          stringResource(R.string.import_model_title),
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.padding(bottom = 8.dp),
        )

        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // Default configs for users to set (excluding tags).
          ConfigEditorsPanel(
            configs = IMPORT_CONFIGS_LLM.filter { it.key != ConfigKeys.TAGS }, 
            values = values
          )

          // Custom Tag Picker section
          Spacer(modifier = Modifier.height(8.dp))
          Text(if (isRtl) "تگ‌های مدل:" else "Model Tags:", fontWeight = FontWeight.Bold)
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            predefinedTags.forEach { tag ->
              val isSelected = selectedTags.contains(tag)
              FilterChip(
                selected = isSelected,
                onClick = {
                  selectedTags = if (isSelected) selectedTags - tag else selectedTags + tag
                },
                label = { Text(tag) }
              )
            }
            selectedTags.filter { !predefinedTags.contains(it) }.forEach { tag ->
              val (bgColor, txtColor) = com.simorgh.ui.common.modelitem.getPastelColorForTag(tag)
              InputChip(
                selected = true,
                onClick = { selectedTags = selectedTags - tag },
                label = { Text(tag, color = txtColor, fontWeight = FontWeight.Bold) },
                colors = androidx.compose.material3.InputChipDefaults.inputChipColors(
                  containerColor = bgColor
                ),
                trailingIcon = { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(12.dp), tint = txtColor) }
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = customTagInput,
              onValueChange = { customTagInput = it },
              label = { Text(if (isRtl) "تگ جدید" else "New Tag") },
              modifier = Modifier.weight(1f),
              singleLine = true
            )
            Button(
              onClick = {
                if (customTagInput.isNotBlank()) {
                  selectedTags = selectedTags + customTagInput.trim()
                  customTagInput = ""
                }
              }
            ) {
              Text(if (isRtl) "افزودن" else "Add")
            }
          }
        }

        // Button row.
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
          horizontalArrangement = Arrangement.End,
        ) {
          // Cancel button.
          TextButton(onClick = { onDismiss() }) { Text(stringResource(R.string.cancel)) }

          // Import button
          Button(
            onClick = {
              val supportedAccelerators =
                (convertValueToTargetType(
                    value = values.get(ConfigKeys.COMPATIBLE_ACCELERATORS.label) ?: SUPPORTED_ACCELERATORS[0].label,
                    valueType = ValueType.STRING,
                  )
                    as String)
                  .split(",")
                  .map { it.trim() }
                  .filter { it.isNotEmpty() }
                  // Removing every accelerator in the dialog used to store
                  // [""] and crash later on accelerators[0].
                  .ifEmpty { listOf(SUPPORTED_ACCELERATORS[0].label) }
              val defaultMaxTokens =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.DEFAULT_MAX_TOKENS.label) ?: DEFAULT_MAX_TOKEN.toFloat(),
                  valueType = ValueType.INT,
                )
                  as Int
              val defaultTopk =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.DEFAULT_TOPK.label) ?: DEFAULT_TOPK.toFloat(),
                  valueType = ValueType.INT,
                )
                  as Int
              val defaultTopp =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.DEFAULT_TOPP.label) ?: DEFAULT_TOPP,
                  valueType = ValueType.FLOAT,
                )
                  as Float
              val defaultTemperature =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.DEFAULT_TEMPERATURE.label) ?: DEFAULT_TEMPERATURE,
                  valueType = ValueType.FLOAT,
                )
                  as Float
              val supportImage =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.SUPPORT_IMAGE.label) ?: false,
                  valueType = ValueType.BOOLEAN,
                )
                  as Boolean
              val supportAudio =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.SUPPORT_AUDIO.label) ?: false,
                  valueType = ValueType.BOOLEAN,
                )
                  as Boolean
              val supportTranslation =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.SUPPORT_TRANSLATION.label) ?: false,
                  valueType = ValueType.BOOLEAN,
                )
                  as Boolean
              val supportEnglishOnly =
                convertValueToTargetType(
                  value = values.get(ConfigKeys.SUPPORT_ENGLISH_ONLY.label) ?: false,
                  valueType = ValueType.BOOLEAN,
                )
                  as Boolean
              val displayName =
                (values.get(ConfigKeys.NAME.label) as? String)?.trim().orEmpty()
                  .ifEmpty { fileName }
              val description =
                (values.get(ConfigKeys.DESCRIPTION.label) as? String)?.trim().orEmpty()
              val tags = selectedTags.toList()
              val downloadUrl = getDownloadUrl(uri)
              val importedModel: ImportedModel =
                ImportedModel.newBuilder()
                  .setFileName(fileName)
                  .setFileSize(fileSize)
                  .setDisplayName(displayName)
                  .setDescription(description)
                  .addAllTags(tags)
                  .setUrl(if (uri.scheme == "http" || uri.scheme == "https") downloadUrl else "")
                  .setLlmConfig(
                    LlmConfig.newBuilder()
                      .addAllCompatibleAccelerators(supportedAccelerators)
                      .setDefaultMaxTokens(defaultMaxTokens)
                      .setDefaultTopk(defaultTopk)
                      .setDefaultTopp(defaultTopp)
                      .setDefaultTemperature(defaultTemperature)
                      .setSupportImage(supportImage)
                      .setSupportAudio(supportAudio)
                      .setSupportMobileActions(supportTranslation)
                      .setSupportEnglishOnly(supportEnglishOnly)
                      .build()
                  )
                  .build()
              onDone(importedModel)
            }
          ) {
            Text(stringResource(R.string.import_label))
          }
        }
      }
    }
  }
}

@Composable
fun ModelImportingDialog(
  uri: Uri,
  info: ImportedModel,
  onDismiss: () -> Unit,
  onDone: (ImportedModel) -> Unit,
) {
  var error by remember { mutableStateOf("") }
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var progress by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(Unit) {
    // Import.
    importModel(
      context = context,
      coroutineScope = coroutineScope,
      fileName = info.fileName,
      fileSize = info.fileSize,
      uri = uri,
      onDone = { onDone(info) },
      onProgress = { progress = it },
      onError = { error = it },
    )
  }

  Dialog(
    properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    onDismissRequest = onDismiss,
  ) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Title.
        Text(
          stringResource(R.string.import_model_title),
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.padding(bottom = 8.dp),
        )

        // No error.
        if (error.isEmpty()) {
          // Progress bar.
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              "${info.fileName} (${info.fileSize.humanReadableSize()})",
              style = MaterialTheme.typography.labelSmall,
            )
            val animatedProgress = remember { Animatable(0f) }
            LinearProgressIndicator(
              progress = { animatedProgress.value },
              modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            LaunchedEffect(progress) {
              animatedProgress.animateTo(progress, animationSpec = tween(150))
            }
          }
        }
        // Has error.
        else {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Rounded.Error,
              contentDescription = stringResource(R.string.cd_error),
              tint = MaterialTheme.colorScheme.error,
            )
            Text(
              error,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(top = 4.dp),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(onClick = { onDismiss() }) { Text(stringResource(R.string.close)) }
          }
        }
      }
    }
  }
}

private fun importModel(
  context: Context,
  coroutineScope: CoroutineScope,
  fileName: String,
  fileSize: Long,
  uri: Uri,
  onDone: () -> Unit,
  onProgress: (Float) -> Unit,
  onError: (String) -> Unit,
) {
  // TODO: handle error.
  coroutineScope.launch(Dispatchers.IO) {
    // If it's a model from the web, we don't need to copy the file over.
    if (uri.scheme == "http" || uri.scheme == "https") {
      Log.d(TAG, "importing web model from $uri. File name: $fileName. File size: $fileSize")
      // Simulate a quick progress animation to show the user it's being added
      // for (i in 1..10) {
      //   kotlinx.coroutines.delay(50)
      //   onProgress(i.toFloat() / 10f)
      // }
      Log.d(TAG, "import done for web model")
      onDone()
      return@launch
    }

    // Get the last component of the uri path as the imported file name.
    val decodedUri = URLDecoder.decode(uri.toString(), StandardCharsets.UTF_8.name())
    Log.d(TAG, "importing model from $decodedUri. File name: $fileName. File size: $fileSize")

    // Create <app_external_dir>/imports if not exist.
    val importsDir = File(context.getExternalFilesDir(null), IMPORTS_DIR)
    if (!importsDir.exists()) {
      importsDir.mkdirs()
    }

    // Import by copying the file over. Copy into a temp file first and only
    // move it over the destination on success, so a failed import cannot
    // truncate a previously imported model with the same name, and an
    // unreadable source cannot be registered as an empty "successful" model.
    val outputFile = File(context.getExternalFilesDir(null), "$IMPORTS_DIR/$fileName")
    // Unique tmp name per attempt: rotating the phone during a multi-GB
    // import cancels this coroutine and starts a fresh one, and both used to
    // write the same "$fileName.tmp" -- the cancelled copy kept running
    // (blocking IO ignores cancellation), interleaved its bytes with the new
    // attempt's, and both called onDone, registering the model twice.
    val tmpFile =
      File(
        context.getExternalFilesDir(null),
        "$IMPORTS_DIR/$fileName.${java.util.UUID.randomUUID()}.tmp",
      )
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var bytesRead: Int
    var lastSetProgressTs: Long = 0
    var importedBytes = 0L
    val inputStream = context.contentResolver.openInputStream(uri)
    if (inputStream == null) {
      onError("Could not open the selected file")
      return@launch
    }
    var outputStream: FileOutputStream? = null
    try {
      outputStream = FileOutputStream(tmpFile)
      run {
        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
          // Blocking IO does not stop on cancellation by itself.
          ensureActive()
          outputStream.write(buffer, 0, bytesRead)
          importedBytes += bytesRead

          // Report progress every 200 ms.
          val curTs = System.currentTimeMillis()
          if (curTs - lastSetProgressTs > 200) {
            Log.d(TAG, "importing progress: $importedBytes, $fileSize")
            lastSetProgressTs = curTs
            if (fileSize != 0L) {
              onProgress(importedBytes.toFloat() / fileSize.toFloat())
            }
          }
        }
      }
    } catch (e: CancellationException) {
      // The dialog went away (rotation/dismiss) and a fresh attempt may
      // already be running; clean up only this attempt's tmp file and do
      // not report an error or success for the dead attempt.
      tmpFile.delete()
      throw e
    } catch (e: Exception) {
      e.printStackTrace()
      tmpFile.delete()
      onError(e.message ?: "Failed to import")
      return@launch
    } finally {
      inputStream.close()
      outputStream?.close()
    }
    // An empty source file copied "successfully" and was registered as a
    // model that can never load. Reject it here, on the copied byte count
    // rather than fileSize: providers that do not report a size give
    // fileSize == 0 for perfectly good files too.
    if (importedBytes == 0L) {
      tmpFile.delete()
      onError("Imported file is empty")
      return@launch
    }
    if (fileSize > 0 && importedBytes != fileSize) {
      tmpFile.delete()
      onError("Imported file is incomplete: $importedBytes of $fileSize bytes")
      return@launch
    }
    // Cancellation can land after the copy finished (rotation/dismiss in
    // that window): the first ensureActive used to throw with the full-size
    // tmp file left behind forever, and the second one -- after the rename
    // -- threw before onDone, leaving a complete model file on disk that
    // was never registered. Clean up this attempt's tmp on cancel, and
    // once renamed, always report success: the file is in place, and a
    // fresh attempt registering the same model is harmless.
    try {
      ensureActive()
    } catch (e: CancellationException) {
      tmpFile.delete()
      throw e
    }
    if (outputFile.exists()) {
      outputFile.delete()
    }
    if (!tmpFile.renameTo(outputFile)) {
      tmpFile.delete()
      onError("Could not move imported file into place")
      return@launch
    }
    Log.d(TAG, "import done")
    onProgress(1f)
    onDone()
  }
}

private fun getFileSizeAndDisplayNameFromUri(context: Context, uri: Uri): Pair<Long, String> {
  if (uri.scheme == "http" || uri.scheme == "https") {
    return Pair(0L, uri.lastPathSegment ?: "")
  }
  val contentResolver = context.contentResolver
  var fileSize = 0L
  var displayName = ""

  try {
    contentResolver
      .query(uri, arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          // Providers may omit a column or return a null DISPLAY_NAME /
          // negative SIZE (unknown). getColumnIndexOrThrow used to discard
          // both values, a null name crashed ensureValidFileName, and a
          // negative size leaked into the progress and size label.
          val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (sizeIndex != -1) {
            fileSize = cursor.getLong(sizeIndex).coerceAtLeast(0L)
          }
          val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (nameIndex != -1) {
            displayName = cursor.getString(nameIndex) ?: ""
          }
        }
      }
  } catch (e: Exception) {
    e.printStackTrace()
    return Pair(0L, "")
  }

  return Pair(fileSize, displayName)
}

// Get the download url for the model.
private fun getDownloadUrl(uri: Uri): String {
  return if (uri.toString().contains("huggingface.co") && uri.toString().contains("/blob/")) {
    uri.toString().replaceFirst("/blob/", "/resolve/")
  } else {
    uri.toString()
  }
}
