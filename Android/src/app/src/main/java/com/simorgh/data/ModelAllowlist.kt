package com.simorgh.data

import android.os.Build
import android.util.Log
import com.simorgh.R
import com.simorgh.common.isPixel10
import com.simorgh.common.isPixelDevice
import com.google.gson.annotations.SerializedName

private const val TAG = "AGModelAllowlist"

data class DefaultConfig(
  @SerializedName("topK") val topK: Int?,
  @SerializedName("topP") val topP: Float?,
  @SerializedName("temperature") val temperature: Float?,
  @SerializedName("accelerators") val accelerators: String?,
  @SerializedName("visionAccelerator") val visionAccelerator: String?,
  @SerializedName("maxContextLength") val maxContextLength: Int?,
  @SerializedName("maxTokens") val maxTokens: Int?,
)

/** A model file on HF for a specific SOC. */
data class SocModelFile(
  @SerializedName("modelFile") val modelFile: String?,
  @SerializedName("url") val url: String?,
  @SerializedName("commitHash") val commitHash: String?,
  @SerializedName("sizeInBytes") val sizeInBytes: Long?,
)

/** A model in the model allowlist. */
data class AllowedModel(
  val name: String,
  val modelId: String,
  val modelFile: String,
  val commitHash: String,
  val description: String,
  val descriptionFa: String? = null,
  val sizeInBytes: Long,
  val defaultConfig: DefaultConfig,
  val taskTypes: List<String>,
  val disabled: Boolean? = null,
  val llmSupportImage: Boolean? = null,
  val llmSupportAudio: Boolean? = null,
  val llmSupportTranslate: Boolean? = null,
  val capabilities: List<ModelCapability>? = null,
  val minDeviceMemoryInGb: Int? = null,
  val requiredFreeRamInGb: Float? = null,
  val bestForTaskTypes: List<String>? = null,
  val localModelFilePathOverride: String? = null,
  val url: String? = null,
  val socToModelFiles: Map<String, SocModelFile>? = null,
  val runtimeType: RuntimeType? = null,
  val aicoreReleaseStage: AICoreModelReleaseStage? = null,
  val aicorePreference: AICoreModelPreference? = null,
  val parentModelName: String? = null,
  val variantLabel: String? = null,
  val capabilityToTaskTypes: Map<ModelCapability, List<String>>? = null,
  val updatableModelFiles: List<ModelFile>? = null,
  val updateInfo: String? = null,
  val tags: List<String>? = null,
) {
  fun toModel(): Model {
    // Construct HF download url.
    var version = commitHash
    var downloadedFileName = modelFile
    var downloadUrl =
      url ?: "https://huggingface.co/$modelId/resolve/$commitHash/$modelFile?download=true"
    var sizeInBytes = sizeInBytes

    // Handle per-soc model files.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      if (socToModelFiles?.isNotEmpty() == true) {
        socToModelFiles.get(SOC)?.let { info ->
          Log.d(TAG, "Found soc-specific model files for model $name: $info")
          // Fall back per-field to the base file: a partial SOC entry used to
          // produce version/fileName "-" and a ".../null/null" download URL,
          // making the model undownloadable on that SOC instead of using the
          // generic file.
          version = info.commitHash ?: version
          downloadedFileName = info.modelFile ?: downloadedFileName
          downloadUrl =
            info.url
              ?: "https://huggingface.co/$modelId/resolve/$version/$downloadedFileName?download=true"
          sizeInBytes = info.sizeInBytes ?: sizeInBytes
        }
      }
    }

    // Config.
    val isLlmModel =
      taskTypes.contains(BuiltInTaskId.LLM_CHAT) ||
        taskTypes.contains(BuiltInTaskId.LLM_PROMPT_LAB) ||
        taskTypes.contains(BuiltInTaskId.LLM_ASK_AUDIO) ||
        taskTypes.contains(BuiltInTaskId.LLM_ASK_IMAGE) ||
        taskTypes.contains(BuiltInTaskId.LLM_TRANSLATE)
    var configs: MutableList<Config> = mutableListOf()
    var llmMaxToken = 1024
    var llmMaxContextLength: Int? = null
    // GPU is removed on Pixel 10 below, so the fallback must not be the GPU
    // default either: a gpu-only accelerators entry in the (remote) allowlist
    // re-added GPU through the ifEmpty fallback, a missing/invalid entry
    // skipped the removal entirely, and the vision accelerator stayed on the
    // GPU default. ModelImportDialog already excludes GPU on Pixel 10.
    val defaultAccelerators =
      if (isPixel10()) listOf(Accelerator.CPU) else DEFAULT_ACCELERATORS
    var accelerators: List<Accelerator> = defaultAccelerators
    var visionAccelerator: Accelerator =
      if (isPixel10()) Accelerator.CPU else DEFAULT_VISION_ACCELERATOR

    var finalDescription = description
    var acceleratorsStr = defaultConfig.accelerators

    if (isPixelDevice()) {
      finalDescription = description.replace(Regex("\\bNPU\\b"), "TPU")
      acceleratorsStr = acceleratorsStr?.replace(Regex("\\bnpu\\b"), "tpu")
    }

    if (isLlmModel) {
      val defaultTopK: Int = defaultConfig.topK ?: DEFAULT_TOPK
      val defaultTopP: Float = defaultConfig.topP ?: DEFAULT_TOPP
      val defaultTemperature: Float = defaultConfig.temperature ?: DEFAULT_TEMPERATURE
      llmMaxToken = defaultConfig.maxTokens ?: 1024
      llmMaxContextLength = defaultConfig.maxContextLength
      if (acceleratorsStr != null) {
        val parsed = parseAccelerators(acceleratorsStr, defaultAccelerators).toMutableList()
        // Remove GPU from pixel 10 devices.
        if (isPixel10()) {
          parsed.remove(Accelerator.GPU)
        }
        accelerators = parsed.ifEmpty { defaultAccelerators }
      }
      if (defaultConfig.visionAccelerator != null) {
        visionAccelerator =
          parseVisionAccelerator(defaultConfig.visionAccelerator, visionAccelerator)
        if (isPixel10() && visionAccelerator == Accelerator.GPU) {
          visionAccelerator = Accelerator.CPU
        }
      }
      val npuOnly =
        accelerators.size == 1 &&
          (accelerators[0] == Accelerator.NPU || accelerators[0] == Accelerator.TPU)
      configs =
        (if (runtimeType == RuntimeType.AICORE) {
            createAICoreConfigs(
              defaultTopK = defaultTopK,
              defaultTemperature = if (defaultTemperature > 1.0f) 1.0f else defaultTemperature,
              defaultMaxToken = llmMaxToken,
              accelerators = accelerators,
            )
          } else if (npuOnly) {
            createLlmChatConfigsForNpuModel(
              defaultMaxToken = llmMaxToken,
              accelerators = accelerators,
            )
          } else {
            createLlmChatConfigs(
              defaultTopK = defaultTopK,
              defaultTopP = defaultTopP,
              defaultTemperature = defaultTemperature,
              defaultMaxToken = llmMaxToken,
              defaultMaxContextLength = llmMaxContextLength,
              accelerators = accelerators,
              supportThinking = capabilities?.contains(ModelCapability.LLM_THINKING) == true,
              supportSpeculativeDecoding =
                capabilities?.contains(ModelCapability.SPECULATIVE_DECODING) == true,
            )
          })
          .toMutableList()
    }

    var learnMoreUrl = "https://huggingface.co/${modelId}"

    if (runtimeType == RuntimeType.AICORE) {
      downloadUrl = ""
      learnMoreUrl = "https://developers.google.com/ml-kit/terms"
    }

    // Misc.
    var showBenchmarkButton = true
    var showRunAgainButton = true
    if (isLlmModel) {
      showBenchmarkButton = false
      showRunAgainButton = false
    }
    return Model(
      name = name,
      version = version,
      info = finalDescription,
      infoFa = descriptionFa ?: "",
      url = downloadUrl,
      sizeInBytes = sizeInBytes,
      minDeviceMemoryInGb = minDeviceMemoryInGb,
      requiredFreeRamInGb = requiredFreeRamInGb,
      configs = configs,
      downloadFileName = downloadedFileName,
      showBenchmarkButton = showBenchmarkButton,
      showRunAgainButton = showRunAgainButton,
      learnMoreUrl = learnMoreUrl,
      llmSupportImage = llmSupportImage == true,
      llmSupportAudio = llmSupportAudio == true,
      llmSupportTranslate = llmSupportTranslate == true,
      capabilities = capabilities ?: emptyList(),
      llmMaxToken = llmMaxToken,
      accelerators = accelerators,
      visionAccelerator = visionAccelerator,
      bestForTaskIds = bestForTaskTypes ?: listOf(),
      localModelFilePathOverride = localModelFilePathOverride ?: "",
      isLlm = isLlmModel,
      runtimeType = runtimeType ?: RuntimeType.LITERT_LM,
      aicoreReleaseStage = aicoreReleaseStage,
      aicorePreference = aicorePreference,
      // A blank/whitespace-only (or self-referencing) parent name hides
      // the model entirely: ModelList only renders models with an empty
      // parent at top level and groups the rest under the exact parent
      // name, so " " or " Gemma " (padded in the remote allowlist)
      // matched no parent card and the variant was unreachable. Trim it
      // and treat blank/self as no parent (standalone model).
      parentModelName =
        parentModelName?.trim()?.takeIf { it.isNotEmpty() && it != name },
      variantLabel = variantLabel,
      capabilityToTaskTypes = capabilityToTaskTypes ?: emptyMap(),
      updatableModelFiles = updatableModelFiles ?: listOf(),
      updateInfo = updateInfo ?: "",
      tags = tags ?: emptyList(),
      latestModelFile = ModelFile(fileName = downloadedFileName, commitHash = version),
      infoRes = when {
          name.contains("Gemma-3n", ignoreCase = true) -> R.string.model_gemma_3n_info
          name.contains("Gemma3-1B-IT", ignoreCase = true) -> R.string.model_gemma3_1b_it_info
          name.startsWith("Qwen", ignoreCase = true) -> R.string.model_qwen_info
          else -> 0
      }
    )
  }

  override fun toString(): String {
    return "$modelId/$modelFile"
  }
}

/** Specific device requirements grouped by a descriptive name. */
data class NamedDeviceGroup(
  @SerializedName("groupName") val groupName: String,
  @SerializedName("description") val description: String? = null,
  @SerializedName("deviceModels") val deviceModels: List<String>,
)

/** Hardware-based constraints for model deployment. */
data class DeviceRequirements(
  @SerializedName("allowedDeviceGroups") val allowedDeviceGroups: List<NamedDeviceGroup>? = null
)

/** The model allowlist. */
data class ModelAllowlist(
  val models: List<AllowedModel>,
  @SerializedName("aicoreRequirements") val aicoreRequirements: DeviceRequirements? = null,
)

