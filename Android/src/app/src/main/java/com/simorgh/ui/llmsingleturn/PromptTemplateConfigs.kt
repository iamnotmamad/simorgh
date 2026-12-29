package com.simorgh.ui.llmsingleturn

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Brush.Companion.linearGradient
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.simorgh.R
import java.util.Locale

enum class PromptTemplateInputEditorType {
  SINGLE_SELECT
}

fun getStringInLocale(context: Context, @StringRes resId: Int, locale: Locale, vararg args: Any): String {
  val configuration = Configuration(context.resources.configuration)
  configuration.setLocale(locale)
  val localizedContext = context.createConfigurationContext(configuration)
  return localizedContext.getString(resId, *args)
}

/**
 * Reads a single-select editor value, falling back to the editor default.
 * The values map is filled from a LaunchedEffect, so it can legitimately
 * lack the entry on the first composition after recreation or a template
 * switch; the old `as String` cast crashed on that instead of using the
 * default the editor itself shows.
 */
internal fun promptEditorStringValue(
  values: Map<String, Any>,
  label: String,
  default: String,
): String = (values[label] as? String)?.takeIf { it.isNotBlank() } ?: default

enum class RewriteToneType(val label: String, @StringRes val labelRes: Int) {
  FORMAL(label = "Formal", labelRes = R.string.prompt_lab_tone_formal),
  CASUAL(label = "Casual", labelRes = R.string.prompt_lab_tone_casual),
  FRIENDLY(label = "Friendly", labelRes = R.string.prompt_lab_tone_friendly),
  POLITE(label = "Polite", labelRes = R.string.prompt_lab_tone_polite),
  ENTHUSIASTIC(label = "Enthusiastic", labelRes = R.string.prompt_lab_tone_enthusiastic),
  CONCISE(label = "Concise", labelRes = R.string.prompt_lab_tone_concise),
}

enum class SummarizationType(val label: String, @StringRes val labelRes: Int) {
  KEY_BULLET_POINT(label = "Key bullet points (3-5)", labelRes = R.string.prompt_lab_summarize_bullet_points),
  SHORT_PARAGRAPH(label = "Short paragraph (1-2 sentences)", labelRes = R.string.prompt_lab_summarize_short_paragraph),
  CONCISE_SUMMARY(label = "Concise summary (~50 words)", labelRes = R.string.prompt_lab_summarize_concise),
  HEADLINE_TITLE(label = "Headline / title", labelRes = R.string.prompt_lab_summarize_headline),
  ONE_SENTENCE_SUMMARY(label = "One-sentence summary", labelRes = R.string.prompt_lab_summarize_one_sentence),
}

enum class LanguageType(val label: String) {
  CPP(label = "C++"),
  JAVA(label = "Java"),
  JAVASCRIPT(label = "JavaScript"),
  KOTLIN(label = "Kotlin"),
  PYTHON(label = "Python"),
  SWIFT(label = "Swift"),
  TYPESCRIPT(label = "TypeScript"),
}

enum class InputEditorLabel(val label: String, @StringRes val labelRes: Int) {
  TONE(label = "Tone", labelRes = R.string.prompt_lab_tone_label),
  STYLE(label = "Style", labelRes = R.string.prompt_lab_style_label),
  LANGUAGE(label = "Language", labelRes = R.string.prompt_lab_language_label),
}

open class PromptTemplateInputEditor(
  open val label: String,
  @StringRes open val labelRes: Int,
  open val type: PromptTemplateInputEditorType,
  open val defaultOption: String = "",
)

/** Single select that shows options in bottom sheet. */
class PromptTemplateSingleSelectInputEditor(
  override val label: String,
  @StringRes override val labelRes: Int,
  val options: List<String> = listOf(),
  val optionResIds: List<Int> = listOf(),
  override val defaultOption: String = "",
) :
  PromptTemplateInputEditor(
    label = label,
    labelRes = labelRes,
    type = PromptTemplateInputEditorType.SINGLE_SELECT,
    defaultOption = defaultOption,
  )

data class PromptTemplateConfig(val inputEditors: List<PromptTemplateInputEditor> = listOf())

private val GEMINI_GRADIENT_STYLE =
  SpanStyle(
    brush = linearGradient(colors = listOf(Color(0xFF4285f4), Color(0xFF9b72cb), Color(0xFFd96570)))
  )

@Suppress("ImmutableEnum")
enum class PromptTemplateType(
  val label: String,
  @StringRes val labelRes: Int,
  val config: PromptTemplateConfig,
  val genFullPrompt:
    (userInput: String, inputEditorValues: Map<String, Any>, context: Context, modelEnglishOnly: Boolean) ->
      AnnotatedString =
    { _, _, _, _ ->
      AnnotatedString("")
    },
  val examplePrompts: List<String> = listOf(),
) {
  FREE_FORM(
    label = "Free form",
    labelRes = R.string.prompt_lab_template_free_form,
    config = PromptTemplateConfig(),
    genFullPrompt = { userInput, _, _, _ -> AnnotatedString(userInput) },
    examplePrompts =
      listOf(
        "Suggest 3 topics for a podcast about \"Friendships in your 20s\".",
        "Outline the key sections needed in a basic logo design brief.",
        "List 3 pros and 3 cons to consider before buying a smart watch.",
        "Write a short, optimistic quote about the future of technology.",
        "Generate 3 potential names for a mobile app that helps users identify plants.",
        "Explain the difference between AI and machine learning in 2 sentences.",
        "Create a simple haiku about a cat sleeping in the sun.",
        "List 3 ways to make instant noodles taste better using common kitchen ingredients.",
      ),
  ),
  REWRITE_TONE(
    label = "Rewrite tone",
    labelRes = R.string.prompt_lab_template_rewrite_tone,
    config =
      PromptTemplateConfig(
        inputEditors =
          listOf(
            PromptTemplateSingleSelectInputEditor(
              label = InputEditorLabel.TONE.label,
              labelRes = InputEditorLabel.TONE.labelRes,
              options = RewriteToneType.entries.map { it.label },
              optionResIds = RewriteToneType.entries.map { it.labelRes },
              defaultOption = RewriteToneType.FORMAL.label,
            )
          )
      ),
    genFullPrompt = { userInput, inputEditorValues, context, modelEnglishOnly ->
      val tone =
        promptEditorStringValue(
          inputEditorValues,
          InputEditorLabel.TONE.label,
          RewriteToneType.FORMAL.label,
        )

      val toneResId = RewriteToneType.entries.find { it.label == tone }?.labelRes
      val toneText = if (modelEnglishOnly) tone else toneResId?.let { context.getString(it) } ?: tone

      val instruction = if (modelEnglishOnly) {
        getStringInLocale(context, R.string.prompt_lab_instruction_rewrite, Locale.ENGLISH, toneText.lowercase(Locale.ROOT))
      } else {
        context.getString(R.string.prompt_lab_instruction_rewrite, toneText.lowercase(Locale.ROOT))
      }
      
      buildAnnotatedString {
        withStyle(GEMINI_GRADIENT_STYLE) {
          append(instruction)
        }
        append(userInput)
      }
    },
    examplePrompts =
      listOf(
        "Hey team, just wanted to remind everyone about the meeting tomorrow @ 10. Be there!",
        "Our new software update includes several bug fixes and performance improvements.",
        "Due to the fact that the weather was bad, we decided to postpone the event.",
        "Please find attached the requested documentation for your perusal.",
        "Welcome to the team. Review the onboarding materials.",
      ),
  ),
  SUMMARIZE_TEXT(
    label = "Summarize text",
    labelRes = R.string.prompt_lab_template_summarize_text,
    config =
      PromptTemplateConfig(
        inputEditors =
          listOf(
            PromptTemplateSingleSelectInputEditor(
              label = InputEditorLabel.STYLE.label,
              labelRes = InputEditorLabel.STYLE.labelRes,
              options = SummarizationType.entries.map { it.label },
              optionResIds = SummarizationType.entries.map { it.labelRes },
              defaultOption = SummarizationType.KEY_BULLET_POINT.label,
            )
          )
      ),
    genFullPrompt = { userInput, inputEditorValues, context, modelEnglishOnly ->
      val style =
        promptEditorStringValue(
          inputEditorValues,
          InputEditorLabel.STYLE.label,
          SummarizationType.KEY_BULLET_POINT.label,
        )

      val styleResId = SummarizationType.entries.find { it.label == style }?.labelRes
      val styleText = if (modelEnglishOnly) style else styleResId?.let { context.getString(it) } ?: style

      val instruction = if (modelEnglishOnly) {
        getStringInLocale(context, R.string.prompt_lab_instruction_summarize, Locale.ENGLISH, styleText.lowercase(Locale.ROOT))
      } else {
        context.getString(R.string.prompt_lab_instruction_summarize, styleText.lowercase(Locale.ROOT))
      }
      
      buildAnnotatedString {
        withStyle(GEMINI_GRADIENT_STYLE) {
          append(instruction)
        }
        append(userInput)
      }
    },
    examplePrompts =
      listOf(
        "The new Pixel phone features an advanced camera system with improved low-light performance and AI-powered editing tools. The display is brighter and more energy-efficient. It runs on the latest Tensor chip, offering faster processing and enhanced security features. Battery life has also been extended, providing all-day power for most users.",
        "Beginning this Friday, January 24, giant pandas Bao Li and Qing Bao are officially on view to the public at the Smithsonian’s National Zoo and Conservation Biology Institute (NZCBI). The 3-year-old bears arrived in Washington this past October, undergoing a quarantine period before making their debut. Under NZCBI’s new agreement with the CWCA, Qing Bao and Bao Li will remain in the United States for ten years, until April 2034, in exchange for an annual fee of \$1 million. The pair are still too young to breed, as pandas only reach sexual maturity between ages 4 and 7. “Kind of picture them as like awkward teenagers right now,” Lally told WUSA9. “We still have about two years before we would probably even see signs that they’re ready to start mating.”",
      ),
  ),
  CODE_SNIPPET(
    label = "Code snippet",
    labelRes = R.string.prompt_lab_template_code_snippet,
    config =
      PromptTemplateConfig(
        inputEditors =
          listOf(
            PromptTemplateSingleSelectInputEditor(
              label = InputEditorLabel.LANGUAGE.label,
              labelRes = InputEditorLabel.LANGUAGE.labelRes,
              options = LanguageType.entries.map { it.label },
              defaultOption = LanguageType.JAVASCRIPT.label,
            )
          )
      ),
    genFullPrompt = { userInput, inputEditorValues, context, modelEnglishOnly ->
      val language =
        promptEditorStringValue(
          inputEditorValues,
          InputEditorLabel.LANGUAGE.label,
          LanguageType.JAVASCRIPT.label,
        )

      val instruction = if (modelEnglishOnly) {
        getStringInLocale(context, R.string.prompt_lab_instruction_code_snippet, Locale.ENGLISH, language)
      } else {
        context.getString(R.string.prompt_lab_instruction_code_snippet, language)
      }
      
      buildAnnotatedString {
        withStyle(GEMINI_GRADIENT_STYLE) {
          append(instruction)
        }
        append(userInput)
      }
    },
    examplePrompts =
      listOf(
        "Create an alert box that says \"Hello, World!\"",
        "Declare an immutable variable named 'appName' with the value \"AI Gallery\"",
        "Print the numbers from 1 to 5 using a for loop.",
        "Write a function that returns the square of an integer input.",
      ),
  ),
}


