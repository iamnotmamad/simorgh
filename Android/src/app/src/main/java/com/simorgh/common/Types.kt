package com.simorgh.common

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CompletableDeferred

interface LatencyProvider {
  val latencyMs: Float
}

data class Classification(val label: String, val score: Float, val color: Color)

data class JsonObjAndTextContent<T>(val jsonObj: T, val textContent: String)

class AudioClip(val audioData: ByteArray, val sampleRate: Int)

open class AgentAction(val name: AgentActionName)

class CallJsAgentAction(
  val url: String,
  val data: String,
  val secret: String = "",
  // Canonical skill name, for analytics identity only. Deriving it from
  // the URL in the consumer leaked the full remote skill URL (including
  // any userinfo) into analytics when the path had no "/skills/" segment,
  // and missed the skill entirely when the import dir name differed.
  val skillName: String = "",
  val result: CompletableDeferred<String> = CompletableDeferred(),
) : AgentAction(name = AgentActionName.CALL_JS_SKILL) {}

class AskInfoAgentAction(
  val dialogTitle: String,
  val fieldLabel: String,
  val result: CompletableDeferred<String> = CompletableDeferred(),
) : AgentAction(name = AgentActionName.ASK_INFO)

class SkillProgressAgentAction(
  val label: String,
  val inProgress: Boolean,
  val addItemTitle: String = "",
  val addItemDescription: String = "",
  val customData: Any? = null,
) : AgentAction(name = AgentActionName.SKILL_PROGRESS)

// Request Android permission to perform certain actions, e.g. read calendar events.
class RequestPermissionAgentAction(
  val permission: String,
  val result: CompletableDeferred<Boolean> = CompletableDeferred(),
) : AgentAction(name = AgentActionName.REQUEST_PERMISSION)

/** Represents the result of a permission request in [AskMcpToolCallPermissionAction]. */
enum class PermissionResult {
  DENY,
  ALLOW_ONCE,
  ALWAYS_ALLOW,
}

/** An [AgentAction] to request user permission for a specific MCP tool call. */
class AskMcpToolCallPermissionAction(
  val toolName: String,
  // URL of the server that will actually run the tool. Tool names are not
  // unique across servers, so persisting an "always allow" grant by tool
  // name alone could grant it on a different server's same-named tool.
  val serverUrl: String,
  val argument: String,
  val result: CompletableDeferred<PermissionResult> = CompletableDeferred(),
) : AgentAction(name = AgentActionName.ASK_MCP_TOOL_CALL_PERMISSION)

enum class AgentActionName() {
  CALL_JS_SKILL,
  SKILL_PROGRESS,
  ASK_INFO,
  REQUEST_PERMISSION,
  ASK_MCP_TOOL_CALL_PERMISSION,
}

data class SkillTryOutChip(
  val icon: ImageVector,
  @StringRes val labelRes: Int,
  @StringRes val promptRes: Int,
  val skillName: String,
)

data class SkillInfo(
  val skillMd: String,
  val skillUrl: String? = null,
  val tryoutChip: SkillTryOutChip? = null,
)

data class SkillsIndex(val skills: List<SkillInfo>)

@JsonClass(generateAdapter = true)
data class CallJsSkillResult(
  val result: String?,
  val error: String?,
  val image: CallJsSkillResultImage?,
  val webview: CallJsSkillResultWebview?,
)

@JsonClass(generateAdapter = true) data class CallJsSkillResultImage(val base64: String?)

@JsonClass(generateAdapter = true)
data class CallJsSkillResultWebview(
  val url: String?,
  val iframe: Boolean?,
  // width/height.
  //
  // In the app the webview always takes the full width of the screen. This value is used to
  // calculate the height of the webview. Default is 4:3.
  val aspectRatio: Float?,
)

