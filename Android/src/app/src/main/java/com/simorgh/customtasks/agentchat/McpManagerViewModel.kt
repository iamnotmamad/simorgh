package com.simorgh.customtasks.agentchat

import android.os.Bundle
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.BuildConfig
import com.simorgh.SimorghEvent
import com.simorgh.firebaseAnalytics
import com.simorgh.proto.McpAuth
import com.simorgh.proto.McpServer
import com.simorgh.proto.McpServers
import com.simorgh.proto.McpTool
import com.simorgh.proto.UserData
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.sse.SSE
import io.modelcontextprotocol.kotlin.sdk.Implementation
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.types.ListToolsRequest
import io.modelcontextprotocol.kotlin.sdk.types.PaginatedRequestParams
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "AGMcpManagerVM"

// Connecting to an MCP server and listing its tools had no time bound at all:
// a server that accepts the TCP connection but never answers (or a half-open
// connection on an unstable network) hung loadMcpServers() forever, so every
// server after it in the sequential load never connected and the loading
// spinner never cleared; adding such a server likewise spun forever with no
// error. Tool *calls* already have a timeout in AgentTools; connect needs one
// too.
private const val MCP_CONNECT_TIMEOUT_MS = 30_000L

// Upper bound on tools/list pages followed per server (see
// initializeClientAndLoadTools); far above any real tool catalog.
private const val MAX_MCP_TOOL_PAGES = 100

data class McpServerState(val mcpServer: McpServer, val client: Client?, val error: String? = null)

data class McpManagerUiState(
  val mcpServers: List<McpServerState> = emptyList(),
  // Initial restore of the saved servers (loadMcpServers).
  val loadingMcpServer: Boolean = false,
  // Adding one new server from the dialog (addMcpServer). This must be a
  // separate flag: the two operations run concurrently (the initial load
  // starts with the agent chat screen, and the user can open the manager and
  // submit the add dialog while saved servers are still connecting). When
  // they shared loadingMcpServer, the initial load finishing cleared the
  // flag mid-add, and the dialog read that as "add finished" -- with no
  // error set yet it dismissed itself and reported success while the new
  // server was still connecting (and if the add then failed, the error had
  // no dialog left to show in, so the server silently never appeared).
  val addingMcpServer: Boolean = false,
  val error: String? = null,
)

@HiltViewModel
class McpManagerViewModel
@Inject
constructor(
  private val mcpServersDataStore: DataStore<McpServers>,
  private val userDataDataStore: DataStore<UserData>,
) : ViewModel() {
  private val _uiState = MutableStateFlow(McpManagerUiState())
  val uiState = _uiState.asStateFlow()

  private val httpClient = HttpClient(Android) { install(SSE) }

  /**
   * Closes MCP clients that have fallen out of the UI state (server removed,
   * replaced by re-adding its URL, or superseded by a reload reconnecting
   * every saved server). Dropping the state alone left each client's
   * Streamable-HTTP transport open -- SSE stream, reconnect loop and server
   * session included -- for the rest of the process lifetime, so every
   * agent-chat entry leaked one live connection per saved server.
   */
  private suspend fun closeClients(clients: Collection<Client?>) {
    for (client in clients.filterNotNull().distinct()) {
      try {
        client.close()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Failed to close MCP client", e)
      }
    }
  }

  /**
   * Loads the persisted MCP servers from the DataStore and initializes their client connections.
   */
  suspend fun loadMcpServers() {
    // 1. Set the loading indicator to signal background restoration is in progress.
    _uiState.update { it.copy(loadingMcpServer = true) }
    // Servers visible now: if one disappears from the UI while we connect, the user removed
    // it during the load and it must not be resurrected below.
    val uiUrlsAtStart = _uiState.value.mcpServers.map { it.mcpServer.url }.toSet()
    withContext(Dispatchers.IO) {
      try {
        // 2. Retrieve the list of configured MCP servers previously saved in DataStore.
        val savedServers = mcpServersDataStore.data.first().mcpServerList
        val loadedStates = savedServers.map { serverProto ->
          try {
            // Map existing tool enablement configurations to preserve user preferences upon
            // reconnect.
            val savedToolsMap = serverProto.toolsList.associate { it.name to it.enabled }
            val savedAlwaysAllowMap = serverProto.toolsList.associate { it.name to it.alwaysAllow }
            val (client, mcpTools) =
              initializeClientAndLoadTools(serverProto.url, savedToolsMap, savedAlwaysAllowMap)
            val serverVersion = client.serverVersion
            val updatedServerProto =
              serverProto
                .toBuilder()
                .clearTools()
                .addAllTools(mcpTools)
                .setEnabled(serverProto.enabled)
                .apply {
                  serverVersion?.name?.let { setName(it) }
                  serverVersion?.version?.let { setVersion(it) }
                  val desc = mcpTools.joinToString(", ") { it.name }
                  if (desc.isNotEmpty()) {
                    setDescription("Tools: $desc")
                  }
                }
                .build()
            McpServerState(mcpServer = updatedServerProto, client = client, error = null)
          } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Error loading MCP server: ${serverProto.url}", e)
            // Fallback: If connection fails during startup, load the server in a disabled state.
            McpServerState(
              mcpServer = serverProto.toBuilder().setEnabled(false).build(),
              client = null,
              error = e.message ?: "Failed to connect",
            )
          }
        }
        // 3. Merge into the live UI state instead of replacing it: connecting can take a
        // while, and servers added meanwhile must survive while servers removed meanwhile
        // must stay removed.
        val loadedByUrl = loadedStates.associateBy { it.mcpServer.url }
        var orphanedClients: List<Client?> = emptyList()
        // Loaded states after overlaying toggles made while connecting; the
        // DataStore re-sync below must persist these, not the raw loaded
        // states, or the toggles are reverted on disk even if the UI keeps
        // them.
        var mergedLoadedByUrl: Map<String, McpServerState> = emptyMap()
        _uiState.update { current ->
          val currentByUrl = current.mcpServers.associateBy { it.mcpServer.url }
          val keptLoaded =
            loadedStates
              .filter { state ->
                val url = state.mcpServer.url
                url !in uiUrlsAtStart || url in currentByUrl
              }
              .map { state ->
                // Keep enable/disable and always-allow toggles made while
                // connecting. Only the server toggle used to be preserved:
                // disabling a tool or revoking its always-allow grant during
                // the (re)connect was silently reverted by this merge and by
                // the DataStore re-sync below, so the tool ran again -- with
                // no permission dialog if always-allow came back -- exactly
                // as if the user had never revoked it.
                val currentServer = currentByUrl[state.mcpServer.url]?.mcpServer
                if (currentServer == null) {
                  state
                } else {
                  val currentToolsByName = currentServer.toolsList.associateBy { it.name }
                  val mergedTools =
                    state.mcpServer.toolsList.map { tool ->
                      val currentTool = currentToolsByName[tool.name]
                      if (currentTool == null) {
                        tool
                      } else {
                        tool
                          .toBuilder()
                          .setEnabled(currentTool.enabled)
                          .setAlwaysAllow(currentTool.alwaysAllow)
                          .build()
                      }
                    }
                  state.copy(
                    mcpServer =
                      state.mcpServer
                        .toBuilder()
                        .setEnabled(currentServer.enabled)
                        .clearTools()
                        .addAllTools(mergedTools)
                        .build()
                  )
                }
              }
          mergedLoadedByUrl = keptLoaded.associateBy { it.mcpServer.url }
          val addedMeanwhile =
            current.mcpServers.filter { it.mcpServer.url !in loadedByUrl }
          val mergedServers = keptLoaded + addedMeanwhile
          // Clients of the previous states for these URLs, and of loaded
          // servers removed while connecting, are unreachable after this
          // merge; collect them for closing below (identity comparison: a
          // kept state may be a copy, but it carries the same client).
          val liveClients = mergedServers.mapNotNull { it.client }
          orphanedClients =
            (loadedStates + current.mcpServers)
              .map { it.client }
              .filter { candidate -> candidate != null && liveClients.none { it === candidate } }
          current.copy(mcpServers = mergedServers, loadingMcpServer = false)
        }
        closeClients(orphanedClients)
        // 4. Re-sync the DataStore the same way: only replace entries that still exist, so
        // a server added during the load is not wiped and a removed one is not resurrected.
        mcpServersDataStore.updateData { currentServers ->
          val merged =
            currentServers.mcpServerList.map { current ->
              val loaded = mergedLoadedByUrl[current.url] ?: loadedByUrl[current.url]
              when {
                loaded == null -> current
                // If loading failed, persist the original state instead of the disabled state
                // used in memory, allowing retries on the next app start.
                loaded.error != null -> current
                else ->
                  loaded.mcpServer.toBuilder().setEnabled(current.enabled).build()
              }
            }
          McpServers.newBuilder().addAllMcpServer(merged).build()
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error reading saved MCP servers", e)
        _uiState.update { it.copy(loadingMcpServer = false) }
      }
    }
  }

  /**
   * Adds a new MCP server by URL, attempts to connect and discover its tools, and persists the
   * updated configuration.
   */
  fun addMcpServer(
    url: String,
    authType: McpAuth.AuthMethodCase,
    headerName: String,
    headerValue: String,
  ) {
    // Trim and validate the auth header before connecting: a pasted header
    // name/value usually carries surrounding whitespace or a trailing
    // newline, which Ktor rejects with a cryptic IllegalArgumentException
    // (and blank fields, allowed by the dialog, failed the same way). The
    // trimmed pair is also what gets persisted, so reconnects stay clean.
    val trimmedHeaderName = headerName.trim()
    val trimmedHeaderValue = headerValue.trim()
    if (authType == McpAuth.AuthMethodCase.REQUEST_HEADER) {
      val headerNameValid =
        trimmedHeaderName.isNotEmpty() &&
          trimmedHeaderName.all {
            it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "!#$%&'*+-.^_`|~"
          }
      val headerValueValid =
        trimmedHeaderValue.isNotEmpty() &&
          trimmedHeaderValue.none { (it.code < 0x20 && it != '\t') || it.code == 0x7f }
      if (!headerNameValid || !headerValueValid) {
        _uiState.update {
          it.copy(
            addingMcpServer = false,
            error = "Enter a valid header name and value (no spaces or line breaks).",
          )
        }
        return
      }
    }
    // Immediately display a loading spinner to the user while connecting, and clear any prior
    // error.
    _uiState.update { it.copy(addingMcpServer = true, error = null) }
    viewModelScope.launch(Dispatchers.IO) {
      try {
        // Construct McpAuth for this call to pass to initializeClientAndLoadTools
        val currentAuthBuilder = McpAuth.newBuilder()
        when (authType) {
          McpAuth.AuthMethodCase.REQUEST_HEADER -> {
            currentAuthBuilder.setRequestHeader(
              McpAuth.RequestHeader.newBuilder()
                .setHeaderName(trimmedHeaderName)
                .setHeaderValue(trimmedHeaderValue)
                .build()
            )
          }
          McpAuth.AuthMethodCase.OAUTH -> {
            currentAuthBuilder.setOauth(McpAuth.OAuth.getDefaultInstance())
          }
          McpAuth.AuthMethodCase.NONE -> {
            currentAuthBuilder.setNone(true)
          }
          else -> {
            currentAuthBuilder.setNone(true)
          }
        }
        val currentAuth = currentAuthBuilder.build()

        // 1. Connect to the remote MCP server and fetch its list of exported tools.
        val (client, mcpTools) = initializeClientAndLoadTools(url, mcpAuth = currentAuth)
        val serverVersion = client.serverVersion
        val mcpServerProto =
          McpServer.newBuilder()
            .setUrl(url)
            .addAllTools(mcpTools)
            .setEnabled(true)
            .apply {
              serverVersion?.name?.let { setName(it) }
              serverVersion?.version?.let { setVersion(it) }
              val desc = mcpTools.joinToString(", ") { it.name }
              if (desc.isNotEmpty()) {
                setDescription("Tools: $desc")
              }
            }
            .build()

        val newState = McpServerState(mcpServer = mcpServerProto, client = client, error = null)

        // 2. Persist the server and tooling configurations to disk, deduplicating by URL.
        mcpServersDataStore.updateData { currentServers ->
          val filtered = currentServers.mcpServerList.filter { it.url != url }
          McpServers.newBuilder().addAllMcpServer(filtered + mcpServerProto).build()
        }

        // Persist auth data
        userDataDataStore.updateData { currentUserData ->
          currentUserData.toBuilder().putMcpAuths(url, currentAuth).build()
        }

        // 3. Update the local StateFlow so the UI updates dynamically.
        var replacedClients: List<Client?> = emptyList()
        _uiState.update { currentState ->
          replacedClients =
            currentState.mcpServers.filter { it.mcpServer.url == url }.map { it.client }
          val filteredStates = currentState.mcpServers.filter { it.mcpServer.url != url }
          currentState.copy(mcpServers = filteredStates + newState, addingMcpServer = false)
        }
        // Re-adding a URL supersedes its old client; close it instead of
        // leaving its transport connected alongside the new one.
        closeClients(replacedClients.filter { it !== client })
        Log.d(TAG, "Analytics: mcp_management, action=add_server, status=success")
        firebaseAnalytics?.logEvent(
          SimorghEvent.MCP_MANAGEMENT.id,
          Bundle().apply {
            putString("action", "add_server")
            putString("status", "success")
          },
        )
      } catch (e: Exception) {
        Log.e(TAG, "Error adding MCP server: $url", e)
        // Fallback: Update the UI state with the error message without preserving the server.
        _uiState.update { currentState ->
          currentState.copy(error = e.message ?: "Failed to connect", addingMcpServer = false)
        }
        Log.d(
          TAG,
          "Analytics: mcp_management, action=add_server, status=failed, error_type=${e.javaClass.simpleName}",
        )
        firebaseAnalytics?.logEvent(
          SimorghEvent.MCP_MANAGEMENT.id,
          Bundle().apply {
            putString("action", "add_server")
            putString("status", "failed")
            putString("error_type", e.javaClass.simpleName)
          },
        )
      }
    }
  }

  /** Clears any connection error. */
  fun clearError() {
    _uiState.update { it.copy(error = null) }
  }

  /** Removes an MCP server by its URL from both the current UI state and persistent DataStore. */
  fun removeMcpServer(url: String) {
    viewModelScope.launch(Dispatchers.IO) {
      mcpServersDataStore.updateData { currentServers ->
        val filtered = currentServers.mcpServerList.filter { it.url != url }
        McpServers.newBuilder().addAllMcpServer(filtered).build()
      }
      // Delete the stored auth header too; otherwise the secret stays on disk forever and
      // silently applies again if the same URL is re-added later.
      userDataDataStore.updateData { currentUserData ->
        currentUserData.toBuilder().removeMcpAuths(url).build()
      }
      var removedClients: List<Client?> = emptyList()
      _uiState.update { currentState ->
        removedClients =
          currentState.mcpServers.filter { it.mcpServer.url == url }.map { it.client }
        currentState.copy(mcpServers = currentState.mcpServers.filter { it.mcpServer.url != url })
      }
      // Actually disconnect: without this the removed server's transport
      // stayed connected (and kept reconnecting) until process death.
      closeClients(removedClients)
    }
  }

  /** Returns true if an MCP server with the given URL is already loaded. */
  fun hasMcpServer(url: String): Boolean {
    return _uiState.value.mcpServers.any { it.mcpServer.url == url }
  }

  /** Generates a textual prompt listing all enabled tools from all enabled MCP servers. */
  fun getToolsPrompt(): String {
    return _uiState.value.mcpServers
      .filter { it.mcpServer.enabled }
      .flatMap { it.mcpServer.toolsList }
      .filter { it.enabled }
      .joinToString("\n\n") { tool ->
        "MCP tool name: \"${tool.name}\"\n- Description: ${tool.description}\n- Input schema: ${tool.inputSchema}"
      }
  }

  /** Generates a summary of enablement state for all servers and tools. */
  fun getSelectedMcpsAndToolsSummary(): String = buildString {
    for (state in _uiState.value.mcpServers) {
      append("${state.mcpServer.url}:${state.mcpServer.enabled};")
      for (tool in state.mcpServer.toolsList) {
        append("${tool.name}:${tool.enabled};")
      }
    }
  }

  /** Enables or disables an entire MCP server, updating both UI state and DataStore persistence. */
  fun setMcpServerEnabled(url: String, enabled: Boolean) {
    _uiState.update { currentState ->
      val updatedServers =
        currentState.mcpServers.map { state ->
          if (state.mcpServer.url == url) {
            state.copy(mcpServer = state.mcpServer.toBuilder().setEnabled(enabled).build())
          } else {
            state
          }
        }
      currentState.copy(mcpServers = updatedServers)
    }
    // After the state update commits, so persistServers reads the new state.
    persistServers()
  }

  /** Enables or disables a specific tool under a given MCP server URL. */
  fun setMcpToolEnabled(url: String, toolName: String, enabled: Boolean) {
    _uiState.update { currentState ->
      val updatedServers =
        currentState.mcpServers.map { state ->
          if (state.mcpServer.url == url) {
            val updatedTools =
              state.mcpServer.toolsList.map { tool ->
                if (tool.name == toolName) {
                  tool.toBuilder().setEnabled(enabled).build()
                } else {
                  tool
                }
              }
            state.copy(
              mcpServer = state.mcpServer.toBuilder().clearTools().addAllTools(updatedTools).build()
            )
          } else {
            state
          }
        }
      currentState.copy(mcpServers = updatedServers)
    }
    // After the state update commits, so persistServers reads the new state.
    persistServers()
  }

  /** Enables or disables all loaded MCP servers in batch. */
  fun setAllMcpServerEnabled(enabled: Boolean) {
    _uiState.update { currentState ->
      val updatedServers =
        currentState.mcpServers.map { state ->
          if (state.error != null) {
            state
          } else {
            state.copy(mcpServer = state.mcpServer.toBuilder().setEnabled(enabled).build())
          }
        }
      currentState.copy(mcpServers = updatedServers)
    }
    // After the state update commits, so persistServers reads the new state.
    persistServers()
  }

  /** Enables or disables all tools under a specific MCP server URL. */
  fun setAllMcpToolsEnabled(url: String, enabled: Boolean) {
    _uiState.update { currentState ->
      val updatedServers =
        currentState.mcpServers.map { state ->
          if (state.mcpServer.url == url) {
            val updatedTools =
              state.mcpServer.toolsList.map { tool -> tool.toBuilder().setEnabled(enabled).build() }
            state.copy(
              mcpServer = state.mcpServer.toBuilder().clearTools().addAllTools(updatedTools).build()
            )
          } else {
            state
          }
        }
      currentState.copy(mcpServers = updatedServers)
    }
    // After the state update commits, so persistServers reads the new state.
    persistServers()
  }

  /** Sets always allow for a specific tool under a given MCP server URL. */
  fun setMcpToolAlwaysAllow(url: String, toolName: String, alwaysAllow: Boolean) {
    _uiState.update { currentState ->
      val updatedServers =
        currentState.mcpServers.map { state ->
          if (state.mcpServer.url == url) {
            val updatedTools =
              state.mcpServer.toolsList.map { tool ->
                if (tool.name == toolName) {
                  tool.toBuilder().setAlwaysAllow(alwaysAllow).build()
                } else {
                  tool
                }
              }
            state.copy(
              mcpServer = state.mcpServer.toBuilder().clearTools().addAllTools(updatedTools).build()
            )
          } else {
            state
          }
        }
      currentState.copy(mcpServers = updatedServers)
    }
    // After the state update commits, so persistServers reads the new state.
    persistServers()
  }

  /**
   * Initializes a streaming transport client for the given URL and fetches its supported tools,
   * restoring their enabled states if available.
   */
  private suspend fun initializeClientAndLoadTools(
    url: String,
    savedToolsMap: Map<String, Boolean>? = null,
    savedAlwaysAllowMap: Map<String, Boolean>? = null,
    mcpAuth: McpAuth? = null,
  ): Pair<Client, List<McpTool>> {
    Log.d(TAG, "Initializing MCP for $url...")
    val client =
      Client(
        clientInfo =
          Implementation(name = "simorgh", version = BuildConfig.VERSION_NAME)
      )
    // Retrieve authentication details from parameter or DataStore and configure the HTTP transport.
    val resolvedAuth = mcpAuth ?: userDataDataStore.data.first().mcpAuthsMap[url]
    val transport =
      if (
        resolvedAuth != null && resolvedAuth.authMethodCase == McpAuth.AuthMethodCase.REQUEST_HEADER
      ) {
        val reqHeader = resolvedAuth.requestHeader
        StreamableHttpClientTransport(
          client = httpClient,
          url = url,
          requestBuilder = { headers.append(reqHeader.headerName, reqHeader.headerValue) },
        )
      } else {
        StreamableHttpClientTransport(client = httpClient, url = url)
      }
    val allTools =
      try {
        withTimeout(MCP_CONNECT_TIMEOUT_MS) {
          client.connect(transport)
          // tools/list is paginated: a server may return only the first
          // page plus a nextCursor. A single listTools() call silently
          // dropped every tool past page one, so the agent could never
          // call them and the tool manager never showed them. Follow the
          // cursor until the server stops sending one, but bound the walk:
          // a buggy/hostile server can hand out cursors forever (the
          // connect timeout would then fail a server that used to load),
          // so stop at a repeated cursor or a generous page cap and keep
          // the tools collected so far. An empty-string cursor is a valid
          // opaque token, so only null ends the list.
          val collected = mutableListOf<io.modelcontextprotocol.kotlin.sdk.types.Tool>()
          val seenCursors = mutableSetOf<String>()
          var cursor: String? = null
          var pages = 0
          while (true) {
            val page =
              client.listTools(
                ListToolsRequest(PaginatedRequestParams(cursor = cursor))
              )
            collected.addAll(page.tools)
            pages++
            val next = page.nextCursor ?: break
            if (pages >= MAX_MCP_TOOL_PAGES || !seenCursors.add(next)) {
              Log.w(TAG, "Stopping MCP tool pagination for $url after $pages pages")
              break
            }
            cursor = next
          }
          collected
        }
      } catch (e: TimeoutCancellationException) {
        // A timeout must surface as an ordinary connection failure, not as
        // cancellation: loadMcpServers() rethrows CancellationException, which
        // would abort loading every remaining server instead of marking just
        // this one failed. Real cancellation of the caller still propagates.
        // Either way the half-open client must be closed: connect() may have
        // succeeded before listTools() hung, and nobody else owns it.
        withContext(NonCancellable) { closeClients(listOf(client)) }
        if (!currentCoroutineContext().isActive) throw e
        throw IllegalStateException(
          "MCP server did not respond within ${MCP_CONNECT_TIMEOUT_MS / 1000}s: $url",
          e,
        )
      } catch (e: CancellationException) {
        withContext(NonCancellable) { closeClients(listOf(client)) }
        throw e
      } catch (e: Exception) {
        // Same leak on an ordinary connect/list failure after the transport
        // opened; the caller only ever receives the exception.
        closeClients(listOf(client))
        throw e
      }
    // A buggy or hostile server can list the same tool name twice. Tool
    // identity everywhere downstream is the name (enable/always-allow maps,
    // the LazyColumn key in the tool manager), so duplicates crashed the
    // tool list with a duplicate-key error and toggled together. Keep the
    // first occurrence.
    val mcpTools =
      allTools.distinctBy { it.name }.map { tool ->
        val isEnabled = savedToolsMap?.get(tool.name) ?: true
        val isAlwaysAllow = savedAlwaysAllowMap?.get(tool.name) ?: false
        // Manually build a valid JSON schema string using public SDK object properties.
        // This avoids restricted library visibility constraints while ensuring robust JSON
        // formatting
        // for cached tools and UI rendering.
        val propertiesJson = tool.inputSchema.properties.toString()
        val requiredJson =
          tool.inputSchema.required?.joinToString(prefix = "[", postfix = "]") { "\"$it\"" } ?: "[]"
        val schemaJson =
          """{"type":"object","properties":$propertiesJson,"required":$requiredJson}"""
        McpTool.newBuilder()
          .setName(tool.name)
          .setDescription(tool.description ?: "")
          .setInputSchema(schemaJson)
          .setEnabled(isEnabled)
          .setAlwaysAllow(isAlwaysAllow)
          .build()
      }
    Log.d(TAG, "Loaded ${mcpTools.size} tools from $url: ${mcpTools.joinToString { it.name }}")
    return Pair(client, mcpTools)
  }

  private fun persistServers() {
    viewModelScope.launch(Dispatchers.IO) {
      // Read the latest UI state at write time instead of persisting the snapshot captured
      // by the caller: rapid toggles launch several of these coroutines and IO dispatch
      // does not guarantee their order, so a stale snapshot could overwrite a newer toggle.
      // Only entries that still exist in the DataStore are updated, so a server removed in
      // the meantime is not resurrected and one added in the meantime is not wiped.
      mcpServersDataStore.updateData { currentServers ->
        // Read inside updateData, not before it: capturing the state first
        // still left a window where this coroutine read toggle N, a second
        // toggle launched and wrote toggle N+1, and then this write landed
        // last and reverted it on disk (the UI kept showing N+1 until the
        // next app start reloaded the stale value). DataStore serializes
        // updateData transforms, so reading here always sees the newest
        // state at the moment this write actually runs.
        val latestByUrl = _uiState.value.mcpServers.associateBy { it.mcpServer.url }
        val merged =
          currentServers.mcpServerList.map { current ->
            val latest = latestByUrl[current.url]
            if (latest == null || latest.error != null) current else latest.mcpServer
          }
        McpServers.newBuilder().addAllMcpServer(merged).build()
      }
    }
  }
}




