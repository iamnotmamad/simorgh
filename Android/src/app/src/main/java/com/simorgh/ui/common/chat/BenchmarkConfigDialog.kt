package com.simorgh.ui.common.chat

// import androidx.compose.ui.tooling.preview.Preview
// import com.simorgh.ui.theme.SimorghTheme
import androidx.compose.runtime.Composable
import com.simorgh.data.Config
import com.simorgh.data.ConfigKeys
import com.simorgh.data.NumberSliderConfig
import com.simorgh.data.ValueType
import com.simorgh.data.convertValueToTargetType
import com.simorgh.ui.common.ConfigDialog

private const val DEFAULT_BENCHMARK_WARM_UP_ITERATIONS = 50f
private const val DEFAULT_BENCHMARK_ITERATIONS = 200f

private val BENCHMARK_CONFIGS: List<Config> =
  listOf(
    NumberSliderConfig(
      key = ConfigKeys.WARM_UP_ITERATIONS,
      sliderMin = 10f,
      sliderMax = 200f,
      defaultValue = DEFAULT_BENCHMARK_WARM_UP_ITERATIONS,
      valueType = ValueType.INT,
    ),
    NumberSliderConfig(
      key = ConfigKeys.BENCHMARK_ITERATIONS,
      sliderMin = 50f,
      sliderMax = 500f,
      defaultValue = DEFAULT_BENCHMARK_ITERATIONS,
      valueType = ValueType.INT,
    ),
  )

private val BENCHMARK_CONFIGS_INITIAL_VALUES =
  mapOf(
    ConfigKeys.WARM_UP_ITERATIONS.label to DEFAULT_BENCHMARK_WARM_UP_ITERATIONS,
    ConfigKeys.BENCHMARK_ITERATIONS.label to DEFAULT_BENCHMARK_ITERATIONS,
  )

/**
 * Composable function to display a configuration dialog for benchmarking a chat message.
 *
 * This function renders a configuration dialog specifically tailored for setting up benchmark
 * parameters. It allows users to specify warm-up and benchmark iterations before running a
 * benchmark test on a given chat message.
 */
@Composable
fun BenchmarkConfigDialog(
  onDismissed: () -> Unit,
  messageToBenchmark: ChatMessage?,
  onBenchmarkClicked: (ChatMessage, warmUpIterations: Int, benchmarkIterations: Int) -> Unit,
) {
  ConfigDialog(
    title = "Benchmark configs",
    okBtnLabel = "Start",
    configs = BENCHMARK_CONFIGS,
    initialValues = BENCHMARK_CONFIGS_INITIAL_VALUES,
    onDismissed = onDismissed,
    onOk = { curConfigValues, _, _ ->
      // Hide config dialog.
      onDismissed()

      // Start benchmark.
      messageToBenchmark?.let { message ->
        val warmUpIterations =
          convertValueToTargetType(
            value = curConfigValues.getValue(ConfigKeys.WARM_UP_ITERATIONS.label),
            valueType = ValueType.INT,
          )
            as Int
        val benchmarkIterations =
          convertValueToTargetType(
            value = curConfigValues.getValue(ConfigKeys.BENCHMARK_ITERATIONS.label),
            valueType = ValueType.INT,
          )
            as Int
        onBenchmarkClicked(message, warmUpIterations, benchmarkIterations)
      }
    },
  )
}

// @Preview(showBackground = true)
// @Composable
// fun BenchmarkConfigDialogPreview() {
//   SimorghTheme {
//     BenchmarkConfigDialog(
//       onDismissed = {},
//       messageToBenchmark = null,
//       onBenchmarkClicked = { _, _, _ -> },
//     )
//   }
// }



