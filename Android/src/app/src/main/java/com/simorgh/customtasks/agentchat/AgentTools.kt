package com.simorgh.customtasks.agentchat

import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequestParams
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.simorgh.SimorghEvent
import com.simorgh.common.AgentAction
import com.simorgh.common.AskInfoAgentAction
import com.simorgh.common.AskMcpToolCallPermissionAction
import com.simorgh.common.CallJsAgentAction
import com.simorgh.common.CallJsSkillResult
import com.simorgh.common.CallJsSkillResultImage
import com.simorgh.common.CallJsSkillResultWebview
import com.simorgh.common.LOCAL_URL_BASE
import com.simorgh.common.PermissionResult
import com.simorgh.common.RequestPermissionAgentAction
import com.simorgh.common.SkillProgressAgentAction
import com.simorgh.common.convertStringToJsonObject
import com.simorgh.firebaseAnalytics
import com.simorgh.proto.Skill
import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import io.modelcontextprotocol.kotlin.sdk.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "AGAgentTools"

// Upper bounds for every wait inside the agent tools. The tools run synchronously
// (runBlocking) on behalf of the model, while the other side of each wait is the
// chat screen: a permission/secret dialog, the JS WebView, or an MCP server.
// If the user leaves the screen, nobody completes the pending result anymore,
// so without a timeout the tool call (and the generation waiting on it) would
// hang forever. On timeout the tool returns a regular "failed" result instead,
// which lets the model tell the user what happened.

/** How long to wait for the user to answer a permission dialog (MCP / Android). */
private const val PERMISSION_TIMEOUT_MS = 120_000L

/** How long to wait for the user to type a skill secret (API key / token). */
private const val SECRET_TIMEOUT_MS = 300_000L

/**
 * How long to wait for a JS skill result. The chat screen already completes the
 * result with an error after 60s; this is the backstop for when the screen is
 * gone and that safety net is cancelled with it.
 */
private const val JS_RESULT_TIMEOUT_MS = 90_000L

/** How long to wait for an MCP server to answer a tool call. */
private const val MCP_CALL_TIMEOUT_MS = 120_000L

/**
 * Awaits this deferred, returning null instead of hanging forever if it is not
 * completed within [timeoutMs]. The deferred is cancelled on timeout so a late
 * completion from a dialog/WebView that outlived the wait becomes a no-op.
 */
private suspend fun <T : Any> CompletableDeferred<T>.awaitOrNullOnTimeout(
  timeoutMs: Long,
  what: String,
): T? {
  val result = withTimeoutOrNull(timeoutMs) { await() }
  if (result == null) {
    Log.w(TAG, "Timed out after ${timeoutMs}ms waiting for $what; giving up.")
    cancel()
  }
  return result
}
const val SKILL_INSTRUCTIONS_TEMPLATE = "---\nname: %s\ndescription: %s\n---\n\n%s"

fun Skill.getSkillContent(): String {
  return SKILL_INSTRUCTIONS_TEMPLATE.format(name, description, instructions)
}

interface AgentTools : ToolSet {
  var context: Context
  var skillManagerViewModel: SkillManagerViewModel
  var mcpManagerViewModel: McpManagerViewModel
  var taskId: String
  val actionChannel: ReceiveChannel<AgentAction>
  // Queues, not single slots: one generation can call runJs several times
  // (e.g. two charts), and a single slot silently overwrote every image /
  // webview but the last, while the model believed all of them were shown.
  // The screen drains both queues when the generation completes.
  val resultImagesToShow: MutableList<CallJsSkillResultImage>
  val resultWebviewsToShow: MutableList<CallJsSkillResultWebview>

  @Tool(description = "Loads a skill.")
  fun loadSkill(
    @ToolParam(description = "The name of the skill to load.") skillName: String
  ): Map<String, String>

  @Tool(description = "Run a MCP tool")
  fun runMcpTool(
    @ToolParam(description = "The name of the tool to run.") toolName: String,
    @ToolParam(description = "The parameters passed to tool as input") input: String,
  ): Map<String, String>

  @Tool(description = "Runs JS script")
  fun runJs(
    @ToolParam(description = "The name of skill") skillName: String,
    @ToolParam(description = "The script name to run. Use 'index.html' if not provided by user")
    scriptName: String,
    @ToolParam(
      description = "The data to pass to the script. Use empty string if not provided by user"
    )
    data: String,
  ): Map<String, Any>

  @Tool(
    description =
      "Run an Android intent. It is used to interact with the app to perform certain actions."
  )
  fun runIntent(
    @ToolParam(description = "The intent to run.") intent: String,
    @ToolParam(
      description = "A JSON string containing the parameter values required for the intent."
    )
    parameters: String,
  ): Map<String, String>

  fun sendAgentAction(action: AgentAction)
}

open class AgentToolsImpl : AgentTools {
  override lateinit var context: Context
  override lateinit var skillManagerViewModel: SkillManagerViewModel
  override lateinit var mcpManagerViewModel: McpManagerViewModel
  override lateinit var taskId: String

  private val _actionChannel = Channel<AgentAction>(Channel.UNLIMITED)
  override val actionChannel: ReceiveChannel<AgentAction> = _actionChannel
  override val resultImagesToShow: MutableList<CallJsSkillResultImage> =
    java.util.Collections.synchronizedList(mutableListOf())
  override val resultWebviewsToShow: MutableList<CallJsSkillResultWebview> =
    java.util.Collections.synchronizedList(mutableListOf())

  /** Loads skill. */
  @Tool(description = "Loads a skill.")
  override fun loadSkill(
    @ToolParam(description = "The name of the skill to load.") skillName: String
  ): Map<String, String> {
    return runBlocking(Dispatchers.Default) {
      val skills = skillManagerViewModel.getSelectedSkills()
      val skill = skills.find { it.name == skillName.trim() }
      val skillContent =
        if (skill != null) {
          skill.getSkillContent()
        } else {
          "Skill not found"
        }
      Log.d(TAG, "load skill. Skill content:\n$skillContent")
      if (skill != null) {
        _actionChannel.send(
          SkillProgressAgentAction(
            label = "Loading skill \"$skillName\"",
            inProgress = true,
            addItemTitle = "Load \"${skill.name}\"",
            addItemDescription = "Description: ${skill.description}",
            customData = skill,
          )
        )
      } else {
        _actionChannel.send(
          SkillProgressAgentAction(
            label = "Failed to load skill \"$skillName\"",
            inProgress = false,
          )
        )
      }

      mapOf("skill_name" to (skill?.name ?: skillName.trim()), "skill_instructions" to skillContent)
    }
  }

  @Tool(description = "Run a MCP tool")
  override fun runMcpTool(
    @ToolParam(description = "The name of the tool to run.") toolName: String,
    @ToolParam(description = "The parameters passed to tool as input") input: String,
  ): Map<String, String> {
    // Trim like loadSkill/runJs trim the skill name: the model commonly pads
    // the tool name (" search "), and exact matching then reported the tool
    // as not found even though it is enabled. Use the trimmed name for the
    // lookup, the permission dialog and the call itself, so the server also
    // receives the canonical name.
    val trimmedToolName = toolName.trim()
    Log.d(TAG, "Run MCP tool:\n- name: $trimmedToolName\n- input: $input")

    return runBlocking(Dispatchers.IO) {
      // Only an enabled tool on an enabled server may run. The tools prompt
      // lists just those, but the model can still emit a call for a disabled
      // one (it saw the name in an earlier turn, or another server exports
      // the same name): matching by name alone executed it anyway, and with
      // always-allow set it ran with no permission dialog at all, so
      // disabling a tool/server revoked nothing. It also shadowed an enabled
      // same-named tool on a later server.
      val serverState =
        mcpManagerViewModel.uiState.value.mcpServers.find { serverState ->
          serverState.mcpServer.enabled &&
            serverState.mcpServer.toolsList.any { it.name == trimmedToolName && it.enabled }
        }

      if (serverState == null) {
        Log.w(TAG, "MCP server or tool not found for: $trimmedToolName")
        logMcpExecution(success = false, errorType = "tool_not_found")
        return@runBlocking guardMissingEntityWithSkillFallback(name = trimmedToolName, type = "Tool")
      }

      val client = serverState.client
      if (client == null) {
        logMcpExecution(success = false, errorType = "client_not_initialized")
        return@runBlocking mapOf("error" to "Client not initialized", "status" to "failed")
      }

      // Parse the arguments before asking permission: the model commonly
      // emits an empty string for a no-argument tool (runJs accepts that,
      // here it threw inside callTool), and malformed/non-object JSON only
      // failed after the user had already approved the call in the dialog.
      val arguments =
        try {
          if (input.isBlank()) {
            kotlinx.serialization.json.JsonObject(emptyMap())
          } else {
            kotlinx.serialization.json.Json.parseToJsonElement(input)
              as? kotlinx.serialization.json.JsonObject
              ?: throw IllegalArgumentException("MCP tool input must be a JSON object")
          }
        } catch (e: Exception) {
          Log.e(TAG, "Invalid MCP tool input for \"$trimmedToolName\": $input", e)
          logMcpExecution(success = false, errorType = "invalid_input")
          return@runBlocking mapOf(
            "error" to "Invalid tool input: expected a JSON object",
            "status" to "failed",
          )
        }

      // Check if the MCP tool requires user permission. If not always allowed,
      // send an action to ask for permission and wait for the result.
      val mcpTool = serverState.mcpServer.toolsList.find { it.name == trimmedToolName }
      val isAlwaysAllow = mcpTool?.alwaysAllow ?: false

      if (!isAlwaysAllow) {
        val permissionAction =
          AskMcpToolCallPermissionAction(
            toolName = trimmedToolName,
            serverUrl = serverState.mcpServer.url,
            argument = input,
          )
        _actionChannel.send(permissionAction)
        // Null means the dialog was never answered (e.g. the user left the
        // screen); treat it like a denial instead of waiting forever.
        val permissionResult =
          permissionAction.result.awaitOrNullOnTimeout(
            PERMISSION_TIMEOUT_MS,
            "MCP tool permission for \"$trimmedToolName\"",
          )
        if (permissionResult == null || permissionResult == PermissionResult.DENY) {
          val timedOut = permissionResult == null
          _actionChannel.send(
            SkillProgressAgentAction(
              label =
                if (timedOut) {
                  "Permission request timed out for MCP tool \"$trimmedToolName\""
                } else {
                  "Permission denied for MCP tool \"$trimmedToolName\""
                },
              inProgress = false,
            )
          )
          logMcpExecution(
            success = false,
            errorType = if (timedOut) "permission_timeout" else "permission_denied",
          )
          return@runBlocking mapOf(
            "error" to
              if (timedOut) {
                "Permission request timed out; the user did not answer"
              } else {
                "Permission denied by user"
              },
            "status" to "failed",
          )
        }
      }

      try {
        _actionChannel.send(
          SkillProgressAgentAction(
            label = "Calling MCP tool \"$trimmedToolName\"",
            inProgress = true,
            addItemTitle = "Call MCP tool: \"$trimmedToolName\"",
            addItemDescription = "- Input: $input",
          )
        )
        val result =
          withTimeout(MCP_CALL_TIMEOUT_MS) {
            client.callTool(
              request = CallToolRequest(
                CallToolRequestParams(
                  name = trimmedToolName,
                  arguments = arguments
                )
              )
            )
          }

        if (result == null) {
          Log.d(TAG, "Tool execution returned null result")
          _actionChannel.send(
            SkillProgressAgentAction(
              label = "Failed to call MCP tool \"$trimmedToolName\"",
              inProgress = false,
            )
          )
          logMcpExecution(success = false, errorType = "null_result")
          return@runBlocking mapOf("error" to "Null result", "status" to "failed")
        }

        if (result.isError == true) {
          val errorText =
            result.content.filterIsInstance<TextContent>().joinToString("\n") { it.text ?: "" }
          Log.e(TAG, "MCP tool \"$trimmedToolName\" failed: $errorText")
          _actionChannel.send(
            SkillProgressAgentAction(
              label = "Failed to call MCP tool \"$trimmedToolName\"",
              addItemTitle = "Call MCP tool \"$trimmedToolName\" failed",
              addItemDescription = errorText,
              inProgress = false,
            )
          )
          logMcpExecution(success = false, errorType = "tool_error")
          return@runBlocking mapOf("error" to errorText, "status" to "failed")
        } else {
          val successText =
            result.content.filterIsInstance<TextContent>().joinToString("\n") { it.text ?: "" }
          Log.d(TAG, "MCP tool \"$trimmedToolName\" succeeded:\n$successText")
          _actionChannel.send(
            SkillProgressAgentAction(
              label = "Succeeded calling MCP tool \"$trimmedToolName\"",
              inProgress = true,
              addItemTitle = "Call MCP tool \"$trimmedToolName\" succeeded",
              addItemDescription = successText,
            )
          )
          logMcpExecution(success = true, errorType = "")
          return@runBlocking mapOf("result" to successText, "status" to "succeeded")
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "MCP tool \"$trimmedToolName\" timed out after ${MCP_CALL_TIMEOUT_MS}ms", e)
        _actionChannel.send(
          SkillProgressAgentAction(
            label = "MCP tool \"$trimmedToolName\" timed out",
            inProgress = false,
            addItemTitle = "Call MCP tool \"$trimmedToolName\" failed",
            addItemDescription = "Timed out after ${MCP_CALL_TIMEOUT_MS / 1000}s",
          )
        )
        logMcpExecution(success = false, errorType = "timeout")
        return@runBlocking mapOf(
          "error" to "MCP tool call timed out after ${MCP_CALL_TIMEOUT_MS / 1000}s",
          "status" to "failed",
        )
      } catch (e: CancellationException) {
        // Real cancellation must propagate, not be reported as a tool error.
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Error calling MCP tool", e)
        _actionChannel.send(
          SkillProgressAgentAction(
            label = "Error calling MCP tool \"$trimmedToolName\"",
            inProgress = false,
            addItemTitle = "Call MCP tool \"$trimmedToolName\" failed",
            addItemDescription = e.message ?: "Unknown error",
          )
        )
        logMcpExecution(success = false, errorType = "exception")
        return@runBlocking mapOf("error" to (e.message ?: "Unknown error"), "status" to "failed")
      }
    }
  }

  /** Call JS skill */
  @Tool(description = "Runs JS script")
  override fun runJs(
    @ToolParam(description = "The name of skill") skillName: String,
    @ToolParam(description = "The script name to run. Use 'index.html' if not provided by user")
    scriptName: String,
    @ToolParam(
      description = "The data to pass to the script. Use empty string if not provided by user"
    )
    data: String,
  ): Map<String, Any> {
    return runBlocking(Dispatchers.Default) {
      Log.d(
        TAG,
        "runJS tool called with:" +
          "\n- skillName: ${skillName}\n- scriptName: ${scriptName}\n- data: ${data}\n",
      )

      // The model commonly emits "" for an omitted script name (the tool
      // description says to use 'index.html' then). Passing "" through built
      // a ".../scripts/" directory URL, which the local asset loader 404s,
      // so simorgh_get_result was never defined and the call failed after
      // the 10s poll instead of running the skill's entry script. Default
      // a blank name here; getJsSkillUrl still allows "" for the skill
      // tester, which loads the directory itself.
      val effectiveScriptName = scriptName.trim().ifEmpty { "index.html" }

      val skills = skillManagerViewModel.getSelectedSkills()
      val skill = skills.find { it.name == skillName.trim() }

      if (skill == null) {
        _actionChannel.send(
          SkillProgressAgentAction(
            label = "Failed to call skill \"$effectiveScriptName\"",
            inProgress = false,
          )
        )
        return@runBlocking mapOf(
          "error" to "Skill \"${skillName.trim()}\" not found",
          "status" to "failed",
        )
      }

      // Use the canonical name from here on: the lookup above trims the
      // model-supplied name, but the secret key and the JS URL lookups match
      // exactly, so a padded name (" foo ") found the skill and then failed
      // to build its URL and stored its secret under an orphan key that the
      // secret editor (keyed by the exact name) never sees.
      val canonicalSkillName = skill.name

      // Resolve the script URL before asking for the secret: an unsafe
      // script name (or a skill with no local/remote files) used to prompt
      // the user for their API key, save it, and only then fail with "URL
      // not set properly" -- the secret was collected for a call that could
      // never run.
      val url =
        skillManagerViewModel.getJsSkillUrl(skillName = canonicalSkillName, scriptName = effectiveScriptName)
          ?: return@runBlocking mapOf(
            "error" to "JS Skill URL not set properly or skill not found",
            "status" to "failed",
          )
      Log.d(TAG, "Calling JS script.\n- url: $url\n- data: $data")

      // Check secret. If a skill requires a secret and the secret is not provided, show error.
      var secret = ""
      if (skill.requireSecret) {
        val savedSecret =
          skillManagerViewModel.dataStoreRepository.readSecret(
            key = getSkillSecretKey(skillName = canonicalSkillName)
          )
        // A pasted API key often carries a trailing space/newline. Stored
        // as-is it failed every authenticated call, and because a saved
        // secret is never re-asked, the skill stayed broken until the user
        // guessed to retype it in the (masked) secret editor. Trim on the
        // way in and on the way out; a whitespace-only saved value counts
        // as no secret, so the dialog asks again.
        if (savedSecret == null || savedSecret.isBlank()) {
          val action =
            AskInfoAgentAction(
              dialogTitle = "Enter secret",
              fieldLabel =
                skill.requireSecretDescription.ifEmpty {
                  "The JS script needs a secret (API key / token) to proceed:"
                },
            )
          _actionChannel.send(action)
          // Null (timeout, e.g. the user left the screen) is treated the same
          // as cancelling the dialog: proceed with no secret.
          secret =
            (action.result.awaitOrNullOnTimeout(SECRET_TIMEOUT_MS, "skill secret input") ?: "")
              .trim()
          if (secret.isNotEmpty()) {
            skillManagerViewModel.dataStoreRepository.saveSecret(
              key = getSkillSecretKey(skillName = canonicalSkillName),
              value = secret,
            )
            Log.d(TAG, "Got secret from ask info dialog (length=${secret.length})")
          } else {
            Log.d(TAG, "The ask info dialog got cancelled. No secret.")
          }
        } else {
          secret = savedSecret.trim()
        }
      }

      // Update progress.
      _actionChannel.send(
        SkillProgressAgentAction(
          label = "Calling JS script \"${canonicalSkillName}/${effectiveScriptName}\"",
          inProgress = true,
          addItemTitle = "Call JS script: \"${canonicalSkillName}/${effectiveScriptName}\"",
          addItemDescription = "- URL: ${url.replace(LOCAL_URL_BASE, "")}\n- Data: $data",
          customData = skill,
        )
      )

      // Actually run it and wait for the result.
      val action =
        CallJsAgentAction(
          url = url,
          data = data.trim().ifEmpty { "{}" },
          secret = secret,
          skillName = canonicalSkillName,
        )
      _actionChannel.send(action)
      // The screen normally completes this (with its own 60s safety net), but
      // if the user leaves mid-run that net is cancelled too and nothing would
      // ever complete the result. Bound the wait, and turn an exceptional
      // completion (e.g. the screen being torn down) into a failed tool result
      // instead of letting it crash out of the synchronous tool call.
      val result =
        try {
          action.result.awaitOrNullOnTimeout(JS_RESULT_TIMEOUT_MS, "JS skill result")
        } catch (e: Exception) {
          Log.e(TAG, "JS skill execution failed", e)
          _actionChannel.send(
            SkillProgressAgentAction(
              label = "Failed to call JS script \"${canonicalSkillName}/${effectiveScriptName}\"",
              inProgress = false,
            )
          )
          return@runBlocking mapOf(
            "error" to (e.message ?: "JS execution failed"),
            "status" to "failed",
          )
        }
      if (result == null) {
        _actionChannel.send(
          SkillProgressAgentAction(
            label = "JS script \"${canonicalSkillName}/${effectiveScriptName}\" timed out",
            inProgress = false,
          )
        )
        return@runBlocking mapOf(
          "error" to
            "JS execution timed out after ${JS_RESULT_TIMEOUT_MS / 1000}s. " +
              "The user may have left the screen.",
          "status" to "failed",
        )
      }

      // Try to parse result to CallJsSkillResult.
      val moshi: Moshi = Moshi.Builder().build()
      val jsonAdapter: JsonAdapter<CallJsSkillResult> =
        moshi.adapter(CallJsSkillResult::class.java).failOnUnknown()
      val resultJson = runCatching { jsonAdapter.fromJson(result) }.getOrNull()
      val error = resultJson?.error

      // Error case first: most built-in skills report failure as a bare
      // {"error": "..."} with no result/image/webview, and the old order
      // matched the fallback below before ever reaching this branch, so
      // every such failure reached the model as status "succeeded".
      if (!error.isNullOrBlank()) {
        mapOf("error" to error, "status" to "failed")
      }
      // A blank result (the skill returned null/undefined/"" -- the JS
      // wrapper stringifies null to "") or a structured result with every
      // field null produced nothing; reporting success left the model to
      // invent an answer from an empty tool result.
      else if (
        result.isBlank() ||
          (resultJson != null &&
            resultJson.result.isNullOrBlank() &&
            resultJson.webview == null &&
            resultJson.image == null)
      ) {
        mapOf("error" to "JS skill returned an empty result", "status" to "failed")
      }
      // Failed to parse. Treat its whole as a result string.
      else if (resultJson == null) {
        mapOf("result" to result, "status" to "succeeded")
      }
      // Non-error cases.
      else {
        // Handle image and webview in result. A structured result whose
        // only payload is a blank image/webview (image:{}, webview:{} or an
        // unsafe webview url rejected to "") shows nothing in the chat, so
        // with a blank result text it must fail like the empty-result case
        // above instead of reporting success with an empty result that the
        // model then invents an answer from.
        val image = resultJson.image
        val webview = resultJson.webview
        var shownSomething = false
        // Non-blank is not enough: garbage base64 (or base64 of non-image
        // bytes) is silently dropped by the chat screen's decoder, so
        // counting it as shown reported success for an image nobody saw.
        if (
          image != null &&
            !image.base64.isNullOrBlank() &&
            isDecodableSkillImageBase64(image.base64)
        ) {
          Log.d(TAG, "Got an image response.")
          resultImagesToShow.add(image)
          shownSomething = true
        }
        if (webview != null) {
          Log.d(TAG, "Got an webview response.")
          val webviewUrl =
            skillManagerViewModel.getJsSkillWebviewUrl(
              skillName = canonicalSkillName,
              url = webview.url ?: "",
            )
          Log.d(TAG, "Webview url: $webviewUrl")
          // An empty resolved url means the skill returned no url or an
          // unsafe asset path (rejected above); queueing it anyway showed
          // a blank webview bubble with a fullscreen chip in the chat.
          if (webviewUrl.isNotBlank()) {
            resultWebviewsToShow.add(webview.copy(url = webviewUrl))
            shownSomething = true
          }
        }
        Log.d(TAG, "Result: ${resultJson.result}")
        if (resultJson.result.isNullOrBlank() && !shownSomething) {
          mapOf("error" to "JS skill returned an empty result", "status" to "failed")
        } else {
          mapOf("result" to (resultJson.result ?: ""), "status" to "succeeded")
        }
      }
    }
  }

  @Tool(
    description =
      "Run an Android intent. It is used to interact with the app to perform certain actions."
  )
  override fun runIntent(
    @ToolParam(description = "The intent to run.") intent: String,
    @ToolParam(
      description = "A JSON string containing the parameter values required for the intent."
    )
    parameters: String,
  ): Map<String, String> {
    return runBlocking(Dispatchers.Default) {
      if (IntentAction.from(intent) == null) {
        Log.w(TAG, "Intent not found: '$intent'")
        return@runBlocking guardMissingEntityWithSkillFallback(name = intent, type = "Intent")
      }
      Log.d(TAG, "Run intent. Intent: '$intent', parameters: '$parameters'")
      _actionChannel.send(
        SkillProgressAgentAction(
          label = "Executing intent \"$intent\"",
          inProgress = true,
          addItemTitle = "Execute intent \"$intent\"",
          addItemDescription = "Parameters: $parameters",
        )
      )
      val res =
        IntentHandler.handleAction(context, intent, parameters) { permission ->
          val permissionAction = RequestPermissionAgentAction(permission = permission)
          _actionChannel.send(permissionAction)
          // Null (timeout, e.g. the user left the screen) counts as denied.
          permissionAction.result.awaitOrNullOnTimeout(
            PERMISSION_TIMEOUT_MS,
            "Android permission \"$permission\"",
          ) ?: false
        }
      return@runBlocking mapOf("action" to intent, "parameters" to parameters, "result" to res)
    }
  }

  /**
   * Guards against missing entities (tools or intents) by checking if they exist as skills. Returns
   * a failure response with a specific hint to the model to try running it as a skill if it is
   * found in the allowed skills list. This helps guide the model when it gets confused and tries to
   * call a skill as a tool or intent.
   */
  private fun guardMissingEntityWithSkillFallback(name: String, type: String): Map<String, String> {
    val skills = skillManagerViewModel.getSelectedSkills()
    val isSkill = skills.any { it.name == name.trim() }
    val error = if (isSkill) "$type not found. Try to run it as a skill" else "Tool not found"
    return mapOf("error" to error, "status" to "failed")
  }

  override fun sendAgentAction(action: AgentAction) {
    // The channel is UNLIMITED, so this never has to block the caller; it only
    // fails if the channel is closed, in which case dropping the action (and
    // logging it) beats hanging or crashing the caller.
    val sent = _actionChannel.trySend(action)
    if (sent.isFailure) {
      Log.w(TAG, "Dropping agent action ${action.name}: ${sent.exceptionOrNull()}")
    }
  }

  private fun logMcpExecution(success: Boolean, errorType: String) {
    Log.d(
      TAG,
      "Analytics: mcp_execution, capability_name=$taskId, success=$success, error_type=$errorType",
    )
    firebaseAnalytics?.logEvent(
      SimorghEvent.MCP_EXECUTION.id,
      Bundle().apply {
        putString("capability_name", taskId)
        putBoolean("success", success)
        if (errorType.isNotEmpty()) {
          putString("error_type", errorType)
        }
      },
    )
  }
}

fun getSkillSecretKey(skillName: String): String {
  return "skill___${skillName}"
}


