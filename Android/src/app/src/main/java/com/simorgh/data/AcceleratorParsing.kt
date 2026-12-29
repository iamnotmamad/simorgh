package com.simorgh.data

/**
 * Parses the comma-separated `accelerators` string from the model allowlist JSON.
 *
 * Tolerates "gpu, cpu" / "GPU" style entries: exact matching used to turn them into an empty
 * accelerator list, which later crashed on `accelerators[0]` when building the model configs.
 * Returns [defaultAccelerators] when the string is null or contains no valid accelerator.
 */
internal fun parseAccelerators(
  acceleratorsStr: String?,
  defaultAccelerators: List<Accelerator>,
): List<Accelerator> {
  if (acceleratorsStr == null) {
    return defaultAccelerators
  }
  val parsed =
    acceleratorsStr
      .split(",")
      .mapNotNull { token ->
        when (token.trim().lowercase()) {
          "cpu" -> Accelerator.CPU
          "gpu" -> Accelerator.GPU
          "npu" -> Accelerator.NPU
          "tpu" -> Accelerator.TPU
          else -> null
        }
      }
      .distinct()
  return parsed.ifEmpty { defaultAccelerators }
}

/**
 * Parses the `visionAccelerator` string from the model allowlist JSON, returning
 * [defaultAccelerator] for null or unrecognized values. Note "tpu" must stay here: it was
 * missing once, so a TPU vision config silently stayed on the GPU default.
 */
internal fun parseVisionAccelerator(
  visionAcceleratorStr: String?,
  defaultAccelerator: Accelerator,
): Accelerator {
  return when (visionAcceleratorStr?.trim()?.lowercase()) {
    "cpu" -> Accelerator.CPU
    "gpu" -> Accelerator.GPU
    "npu" -> Accelerator.NPU
    "tpu" -> Accelerator.TPU
    else -> defaultAccelerator
  }
}
