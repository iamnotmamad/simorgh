package com.simorgh.customtasks.mobileactions

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.Composable
import com.simorgh.R
import com.simorgh.runtime.runtimeHelper
import com.simorgh.customtasks.common.CustomTask
import com.simorgh.customtasks.common.CustomTaskData
import com.simorgh.data.BuiltInTaskId
import com.simorgh.data.Category
import com.simorgh.data.Model
import com.simorgh.data.Task
import com.google.ai.edge.litertlm.Contents
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope

/**
 * A custom task that demonstrates how to use LLM for text translation.
 */
class TranslateTask @Inject constructor() : CustomTask {

  override val task =
    Task(
      id = BuiltInTaskId.LLM_TRANSLATE,
      label = "Translate",
      labelRes = R.string.task_llm_translate_label,
      description = "Intelligent text translation using language models",
      descriptionRes = R.string.task_llm_translate_description,
      shortDescription = "Text translation",
      shortDescriptionRes = R.string.task_llm_translate_short_description,
      docUrl = "https://simorgh.app",
      sourceCodeUrl =
        "https://github.com/simorgh-app/gallery/blob/main/Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/mobileactions",
      category = Category.LLM,
      icon = Icons.Outlined.Translate,
      agentNameRes = R.string.chat_agent_agent_name,
      models = mutableListOf(),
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
      systemInstruction = systemInstruction ?: Contents.of("You are a professional translator. Translate the given text accurately while maintaining the original meaning and tone."),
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
    val customTaskData = data as CustomTaskData
    TranslateScreen(
      task = task,
      modelManagerViewModel = customTaskData.modelManagerViewModel,
      bottomPadding = customTaskData.bottomPadding,
      setAppBarControlsDisabled = customTaskData.setAppBarControlsDisabled,
    )
  }
}




