package com.simorgh.ui.llmsingleturn

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.runtime.Composable
import com.simorgh.R
import com.simorgh.runtime.runtimeHelper
import com.simorgh.customtasks.common.CustomTask
import com.simorgh.customtasks.common.CustomTaskDataForBuiltinTask
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Category
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.google.ai.edge.litertlm.Contents
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope

class LlmSingleTurnTask @Inject constructor() : CustomTask {
  override val task: Task =
    Task(
      id = BuiltInTaskId.LLM_PROMPT_LAB,
      label = "Prompt Lab",
      labelRes = R.string.task_llm_prompt_lab_label,
      category = Category.LLM,
      icon = Icons.Outlined.Widgets,
      models = mutableListOf(),
      description = "Single turn use cases with on-device large language models",
      descriptionRes = R.string.task_llm_prompt_lab_description,
      shortDescription = "Single turn use cases",
      shortDescriptionRes = R.string.task_llm_prompt_lab_short_description,
      docUrl = "https://github.com/simorgh-app/LiteRT-LM/blob/main/kotlin/README.md",
      sourceCodeUrl =
        "https://github.com/simorgh-app/gallery/blob/main/Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/llmchat/LlmChatModelHelper.kt",
      textInputPlaceHolderRes = R.string.text_input_placeholder_llm_chat,
    )

  override fun initializeModelFn(
    context: Context,
    coroutineScope: CoroutineScope,
    model: Model,
    systemInstruction: Contents?,
    onDone: (String) -> Unit,
  ) {
    // runtimeHelper so AICore models are not loaded from a file path.
    model.runtimeHelper.initialize(
      context = context,
      model = model,
      taskId = task.id,
      supportImage = false,
      supportAudio = false,
      onDone = onDone,
      systemInstruction = systemInstruction,
      coroutineScope = coroutineScope,
    )
  }

  override fun cleanUpModelFn(
    context: Context,
    coroutineScope: CoroutineScope,
    model: Model,
    onDone: () -> Unit,
  ) {
    model.runtimeHelper.cleanUp(model = model, onDone = onDone)
  }

  @Composable
  override fun MainScreen(data: Any) {
    val myData = data as CustomTaskDataForBuiltinTask
    LlmSingleTurnScreen(
      modelManagerViewModel = myData.modelManagerViewModel,
      navigateUp = myData.onNavUp,
    )
  }
}

@Module
@InstallIn(SingletonComponent::class) // Or another component that fits your scope
internal object LlmSingleTurnTaskModule {
  @Provides
  @IntoSet
  fun provideTask(): CustomTask {
    return LlmSingleTurnTask()
  }
}



