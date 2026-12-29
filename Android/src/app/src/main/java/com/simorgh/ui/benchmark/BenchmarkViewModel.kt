package com.simorgh.ui.benchmark

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.BuildConfig
import com.simorgh.data.DataStoreRepository
import com.simorgh.data.Model
import com.simorgh.data.RuntimeType
import com.simorgh.proto.BenchmarkResult
import com.simorgh.proto.LlmBenchmarkBasicInfo
import com.simorgh.proto.LlmBenchmarkResult
import com.simorgh.proto.LlmBenchmarkStats
import com.simorgh.proto.ValueSeries
import com.simorgh.runtime.runtimeHelper
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.benchmark
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

private const val TAG = "AGBenchmarkVM"

enum class Aggregation(val label: String) {
  AVG(label = "avg"),
  MEDIAN(label = "median"),
  MIN(label = "min"),
  MAX(label = "max"),
  // P25(label = "p25"),
  // P75(label = "p75"),
}

data class BenchmarkResultInfo(
  val id: String,
  val benchmarkResult: BenchmarkResult,
  val expanded: Boolean = false,
  val basicInfoExpanded: Boolean = true,
  val statsExpanded: Boolean = true,
  val aggregation: Aggregation = Aggregation.AVG,
)

data class BenchmarkUiState(
  val results: List<BenchmarkResultInfo> = listOf(),
  val baselineResult: BenchmarkResultInfo? = null,
  val showResultsViewer: Boolean = false,
  val running: Boolean = false,
  val totalRunCount: Int = 0,
  val completedRunCount: Int = 0,
)

@HiltViewModel
class BenchmarkViewModel
@Inject
constructor(
  @ApplicationContext private val appContext: Context,
  val dataStoreRepository: DataStoreRepository,
) : ViewModel() {
  protected val _uiState = MutableStateFlow(BenchmarkUiState())
  val uiState = _uiState.asStateFlow()

  init {
    // Load results from storage.
    val storedResults = dataStoreRepository.getAllBenchmarkResults()
    Log.d(TAG, "Loaded ${storedResults.size} benchmark results")
    setBenchmarkResults(results = storedResults)
    collapseAll()
  }

  @OptIn(ExperimentalApi::class)
  fun runBenchmark(
    model: Model,
    accelerator: String,
    prefillTokens: Int,
    decodeTokens: Int,
    runCount: Int,
  ) {
    // The run button stays enabled while a benchmark is running, so a second tap used to
    // start a parallel benchmark on the same model/cache dir. Claim the running flag
    // synchronously (this is called from the UI thread) before launching.
    if (_uiState.value.running) {
      Log.w(TAG, "Benchmark already running; ignoring duplicate run request")
      return
    }
    setRunning(running = true)
    viewModelScope.launch(Dispatchers.Default) {
      try {
        runBenchmarkInternal(
          model = model,
          accelerator = accelerator,
          prefillTokens = prefillTokens,
          decodeTokens = decodeTokens,
          runCount = runCount,
        )
      } finally {
        // Always clear the flag, even if result saving throws, so the screen is not
        // stuck in the running state forever.
        setRunning(running = false)
      }
    }
  }

  @OptIn(ExperimentalApi::class)
  private suspend fun runBenchmarkInternal(
    model: Model,
    accelerator: String,
    prefillTokens: Int,
    decodeTokens: Int,
    runCount: Int,
  ) {
      setRunProgress(completedRunCount = 0)
      setTotalRunCount(totalRunCount = runCount)
      setShowResultsViewer(showResultsViewer = true)

      val parts: List<String> =
        listOf(
          "- model: ${model.name}",
          "- accelerator: $accelerator",
          "- prefill tokens: $prefillTokens",
          "- decode tokens: $decodeTokens",
          "- runs: $runCount",
        )
      Log.d(TAG, "Running benchmark: ${parts.joinToString("\n")}")

      // TODO: handle error.
      val startMs = System.currentTimeMillis()
      val prefillSpeeds = mutableListOf<Double>()
      val decodeSpeeds = mutableListOf<Double>()
      val timesToFirstToken = mutableListOf<Double>()
      var firstInitTime = 0.0
      val nonFirstInitTimes = mutableListOf<Double>()
      var endMs = 0L
      if (model.runtimeType == RuntimeType.AICORE) {
        val initStart = System.currentTimeMillis()
        val initialized = ensureModelInitialized(model)
        val initLatency = System.currentTimeMillis() - initStart
        if (!initialized) {
          Log.e(TAG, "Failed to initialize AICore model for benchmark")
          return
        }
        firstInitTime = initLatency.toDouble()

        for (i in 0 until runCount) {
          Log.d(TAG, "Start running AICore benchmark #$i...")
          // AICore runInference appends every exchange to the model's chat history
          // and sends that history with the next prompt. Without a reset, run #2
          // onwards prefilled the previous benchmark prompts/responses on top of
          // the requested token count (inflating/deflating the measured speeds and
          // eventually overflowing the context), and the synthetic "a a a..."
          // exchanges stayed in the user's chat context after the benchmark.
          model.runtimeHelper.resetConversation(model = model)
          val prompt = "a ".repeat(prefillTokens)

          var outputText = ""
          var done = false
          var errorOccurred = false
          var timeToFirstTokenVal = -1.0

          try {
            val latency =
              suspendCancellableCoroutine<Long> { continuation ->
                val startTime = System.currentTimeMillis()
                model.runtimeHelper.runInference(
                  model = model,
                  input = prompt,
                  images = emptyList(),
                  audioClips = emptyList(),
                  resultListener = { partial, isDone, _ ->
                    if (partial.isNotEmpty() && timeToFirstTokenVal < 0) {
                      timeToFirstTokenVal = (System.currentTimeMillis() - startTime) / 1000.0
                    }
                    outputText += partial
                    if (isDone) {
                      done = true
                      // The runtime may still deliver onError (or a second done) after
                      // this; resuming twice throws IllegalStateException and crashes.
                      if (continuation.isActive) {
                        continuation.resume(System.currentTimeMillis() - startTime)
                      }
                    }
                  },
                  cleanUpListener = {},
                  onError = { errMsg ->
                    Log.e(TAG, "AICore benchmark run failed: $errMsg")
                    errorOccurred = true
                    if (continuation.isActive) {
                      continuation.resume(-1L)
                    }
                  },
                  coroutineScope = viewModelScope,
                  extraContext = null,
                )
              }

            if (errorOccurred || latency < 0) {
              // A failed run is not a 0 tokens/sec measurement. Adding zero samples
              // dragged avg/median/min of every series down and saved an all-zero
              // result when every run failed. Skip the sample; still advance the
              // progress counter (the old `continue` skipped it and the progress
              // text froze below the total).
              setRunProgress(completedRunCount = i + 1)
              continue
            }

            val outputTokens = outputText.split(Regex("\\s+")).filter { it.isNotEmpty() }.size * 1.3
            val totalLatencyS = latency / 1000.0
            val prefillSpeedVal =
              if (timeToFirstTokenVal > 0) prefillTokens / timeToFirstTokenVal else 0.0
            val decodeTimeS =
              if (timeToFirstTokenVal > 0) totalLatencyS - timeToFirstTokenVal else totalLatencyS
            val decodeSpeedVal = if (decodeTimeS > 0) outputTokens / decodeTimeS else 0.0

            prefillSpeeds.add(prefillSpeedVal)
            decodeSpeeds.add(decodeSpeedVal)
            timesToFirstToken.add(
              if (timeToFirstTokenVal >= 0) timeToFirstTokenVal else latency / 1000.0
            )
            // AICore does not re-initialize between runs, so there is no steady-state
            // init time to record; the old 0.0 samples fabricated one.
          } catch (e: Exception) {
            Log.e(TAG, "Exception during AICore benchmark run", e)
          }

          setRunProgress(completedRunCount = i + 1)
        }
        // Leave no benchmark exchange behind in the chat history.
        model.runtimeHelper.resetConversation(model = model)
        endMs = System.currentTimeMillis()
      } else {
        // Create a temporary cache dir to run benchmark in.
        val timestamp = System.currentTimeMillis()
        var needCleanUpCacheDir = true
        val benchmarkCacheDir = File(appContext.cacheDir, "benchmark_$timestamp")
        var cacheDirPath = benchmarkCacheDir.absolutePath
        if (!benchmarkCacheDir.mkdirs()) {
          Log.e(
            TAG,
            "Failed to create benchmark cache directory: ${benchmarkCacheDir.absolutePath}",
          )
          cacheDirPath = appContext.cacheDir.absolutePath
          needCleanUpCacheDir = false
        }
        Log.d(TAG, "Using benchmark cache dir: $cacheDirPath")
        val backend: Backend =
          when (accelerator.lowercase()) {
            "gpu" -> Backend.GPU()
            "npu",
            "tpu" -> Backend.NPU(nativeLibraryDir = appContext.applicationInfo.nativeLibraryDir)
            else -> Backend.CPU()
          }
        val modelPath = model.getPath(context = appContext)
        for (i in 0 until runCount) {
          Log.d(TAG, "Start running #$i...")
          try {
              val benchmarkInfo =
                benchmark(
                  modelPath = modelPath,
                  backend = backend,
                  prefillTokens = prefillTokens,
                  decodeTokens = decodeTokens,
                  cacheDir = cacheDirPath,
                )
              Log.d(TAG, "Done #$i")
    
              val initTimeMs = benchmarkInfo.initTimeInSecond * 1000.0
              // Key on successful samples, not the loop index: if run #0 failed, the
              // first successful run is still the first-init measurement, and the old
              // index check left firstInitTime at 0 while filing it as steady-state.
              if (prefillSpeeds.isEmpty()) {
                firstInitTime = initTimeMs
              } else {
                nonFirstInitTimes.add(initTimeMs)
              }
              prefillSpeeds.add(benchmarkInfo.lastPrefillTokensPerSecond)
              decodeSpeeds.add(benchmarkInfo.lastDecodeTokensPerSecond)
              timesToFirstToken.add(benchmarkInfo.timeToFirstTokenInSecond)
          } catch (e: Throwable) {
              // Same as the AICore path: a failed run contributes no sample instead
              // of a fabricated 0.0 in every series.
              Log.e(TAG, "Benchmark run #$i failed", e)
          }

          // Mark finish for this run.
          setRunProgress(completedRunCount = i + 1)
        }
        endMs = System.currentTimeMillis()
        if (needCleanUpCacheDir) {
          benchmarkCacheDir.deleteRecursively()
          Log.d(TAG, "Cleaned up benchmark cache dir: ${benchmarkCacheDir.absolutePath}")
        }
      }

      if (prefillSpeeds.isEmpty()) {
        // Every run failed: saving the result would persist an all-zero entry that
        // looks like a real (terrible) measurement and poisons baseline comparisons.
        Log.e(TAG, "Benchmark produced no successful runs; not saving a result")
        return
      }

      // Create and add benchmark result.
      val basicInfo =
        LlmBenchmarkBasicInfo.newBuilder()
          .setStartMs(startMs)
          .setEndMs(endMs)
          .setModelName(model.name)
          .setAccelerator(accelerator)
          .setPrefillTokens(prefillTokens)
          .setDecodeTokens(decodeTokens)
          .setNumberOfRuns(prefillSpeeds.size)
          .setAppVersion(BuildConfig.VERSION_NAME)
          .build()
      val stats =
        LlmBenchmarkStats.newBuilder()
          .setPrefillSpeed(calculateValueSeries(prefillSpeeds))
          .setDecodeSpeed(calculateValueSeries(decodeSpeeds))
          .setTimeToFirstToken(calculateValueSeries(timesToFirstToken))
          .setFirstInitTimeMs(firstInitTime)
          .setNonFirstInitTimeMs(calculateValueSeries(nonFirstInitTimes))
          .build()

      val result =
        BenchmarkResult.newBuilder()
          .setLlmResult(
            LlmBenchmarkResult.newBuilder().setBaiscInfo(basicInfo).setStats(stats).build()
          )
          .build()
      val newId = addBenchmarkResult(result = result)
      collapseAll()
      setExpanded(id = newId, expanded = true)
  }

  // Every mutation below computes the next state from the state passed to
  // update {}, never from a list read beforehand: a benchmark finishing on
  // Dispatchers.Default prepends its result while the user expands, deletes
  // or re-baselines results on the main thread, and the old
  // read-list-then-overwrite pattern silently dropped whichever change
  // landed in between (including the just-finished result itself).
  fun setShowResultsViewer(showResultsViewer: Boolean) {
    _uiState.update { it.copy(showResultsViewer = showResultsViewer) }
  }

  fun setRunning(running: Boolean) {
    _uiState.update { it.copy(running = running) }
  }

  fun setTotalRunCount(totalRunCount: Int) {
    _uiState.update { it.copy(totalRunCount = totalRunCount) }
  }

  fun setRunProgress(completedRunCount: Int) {
    _uiState.update { it.copy(completedRunCount = completedRunCount) }
  }

  fun addBenchmarkResult(result: BenchmarkResult): String {
    // Add the new result to the beginning of the list.
    val newId = "${Random.nextDouble()}"
    val newInfo =
      BenchmarkResultInfo(
        benchmarkResult = result,
        id = newId,
        basicInfoExpanded = true,
        statsExpanded = true,
      )
    _uiState.update { it.copy(results = listOf(newInfo) + it.results) }

    // Save to storage.
    dataStoreRepository.addBenchmarkResult(result)

    return newId
  }

  fun setBenchmarkResults(results: List<BenchmarkResult>) {
    _uiState.update {
      it.copy(
        results =
          results.map { result ->
            BenchmarkResultInfo(
              benchmarkResult = result,
              expanded = false,
              id = "${Random.nextDouble()}",
              basicInfoExpanded = false,
              statsExpanded = true,
            )
          }
      )
    }
  }

  fun deleteBenchmarkResult(id: String) {
    var deletedResult: BenchmarkResultInfo? = null
    _uiState.update { state ->
      val index = state.results.indexOfFirst { it.id == id }
      deletedResult = state.results.getOrNull(index)
      if (deletedResult == null) {
        state
      } else {
        state.copy(
          results = state.results.filterIndexed { i, _ -> i != index },
          baselineResult = if (state.baselineResult?.id == id) null else state.baselineResult,
        )
      }
    }
    val deleted = deletedResult
    if (deleted == null) {
      Log.w(TAG, "Benchmark result with id $id not found.")
    } else {
      // Delete from storage by value, not by the UI index: a result
      // prepended by a finishing benchmark between reading the index and
      // deleting shifted every stored entry, so the index removed a
      // different result than the one the user deleted.
      dataStoreRepository.deleteBenchmarkResult(result = deleted.benchmarkResult)
    }
  }

  fun setBaseline(id: String) {
    var found = true
    _uiState.update { state ->
      found = true
      if (id == state.baselineResult?.id) {
        state.copy(baselineResult = null)
      } else {
        val result = state.results.firstOrNull { it.id == id }
        found = result != null
        if (result == null) state else state.copy(baselineResult = result)
      }
    }
    if (!found) {
      Log.w(TAG, "Benchmark result with id $id not found.")
    }
  }

  fun clearBaseline() {
    _uiState.update { it.copy(baselineResult = null) }
  }

  private fun updateResult(id: String, transform: (BenchmarkResultInfo) -> BenchmarkResultInfo) {
    var found = false
    _uiState.update { state ->
      found = state.results.any { it.id == id }
      if (!found) {
        state
      } else {
        state.copy(results = state.results.map { if (it.id == id) transform(it) else it })
      }
    }
    if (!found) {
      Log.w(TAG, "Benchmark result with id $id not found.")
    }
  }

  fun setExpanded(id: String, expanded: Boolean) {
    updateResult(id) {
      it.copy(expanded = expanded, basicInfoExpanded = expanded, statsExpanded = expanded)
    }
  }

  fun setBasicInfoExpanded(id: String, expanded: Boolean) {
    updateResult(id) { it.copy(basicInfoExpanded = expanded) }
  }

  fun setStatsExpanded(id: String, expanded: Boolean) {
    updateResult(id) { it.copy(statsExpanded = expanded) }
  }

  fun expandAll() {
    _uiState.update { state ->
      state.copy(
        results =
          state.results.map {
            it.copy(expanded = true, statsExpanded = true, basicInfoExpanded = true)
          }
      )
    }
  }

  fun collapseAll() {
    _uiState.update { state ->
      state.copy(
        results =
          state.results.map {
            it.copy(expanded = false, statsExpanded = false, basicInfoExpanded = false)
          }
      )
    }
  }

  fun setAggregation(id: String, aggregation: Aggregation) {
    _uiState.update { state ->
      val newResults =
        state.results.map { if (it.id == id) it.copy(aggregation = aggregation) else it }
      state.copy(
        results = newResults,
        baselineResult =
          if (state.baselineResult?.id == id) {
            newResults.firstOrNull { it.id == id } ?: state.baselineResult
          } else {
            state.baselineResult
          },
      )
    }
  }

  private fun calculateValueSeries(values: List<Double>): ValueSeries {
    if (values.isEmpty()) {
      return ValueSeries.getDefaultInstance()
    }

    val sortedValues = values.sorted()
    val size = sortedValues.size

    val min = sortedValues.first()
    val max = sortedValues.last()
    val avg = values.average()

    // Helper function to get the value at a specific percentile (0.0 to 1.0)
    fun getPercentile(p: Double): Double {
      if (size == 1) return sortedValues[0]
      val index = p * (size - 1)
      val lower = floor(index).toInt()
      val upper = ceil(index).toInt()
      if (lower == upper) {
        return sortedValues[lower]
      }
      val weight = index - lower
      return sortedValues[lower] * (1 - weight) + sortedValues[upper] * weight
    }

    val median = getPercentile(0.5)
    val pct25 = getPercentile(0.25)
    val pct75 = getPercentile(0.75)

    return ValueSeries.newBuilder()
      .addAllValue(values)
      .setMin(min)
      .setMax(max)
      .setAvg(avg)
      .setMedium(median) // Proto field is named 'medium'
      .setPct25(pct25)
      .setPct75(pct75)
      .build()
  }

  private suspend fun ensureModelInitialized(model: Model): Boolean {
    if (model.instance != null) {
      return true
    }
    return suspendCancellableCoroutine { continuation ->
      model.runtimeHelper.initialize(
        context = appContext,
        model = model,
        taskId = "",
        supportImage = false,
        supportAudio = false,
        onDone = { error ->
          if (continuation.isActive) {
            if (model.instance != null) {
              continuation.resume(true)
            } else {
              Log.e(TAG, "Failed to initialize model for benchmark: $error")
              continuation.resume(false)
            }
          }
        },
        systemInstruction = null,
        tools = emptyList(),
        enableConversationConstrainedDecoding = false,
        coroutineScope = viewModelScope,
      )
    }
  }
}


