package com.simorgh.customtasks.agentchat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simorgh.R
import com.simorgh.SimorghEvent
import com.simorgh.common.LOCAL_URL_BASE
import com.simorgh.common.SkillTryOutChip
import com.simorgh.common.getJsonResponse
import com.simorgh.data.AllowedSkill
import com.simorgh.data.DataStoreRepository
import com.simorgh.data.SkillAllowlist
import com.simorgh.firebaseAnalytics
import com.simorgh.proto.Skill
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.Reader
import java.net.URL
import javax.inject.Inject
import kotlin.collections.joinToString
import kotlin.io.encoding.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AGSkillManagerVM"

private const val SKILL_ALLOWLIST_URL = ""

// SKILL.md comes from a user-supplied URL or a user-picked directory, so it is
// untrusted input: readText() with no cap let a hostile/huge file (or a server
// streaming forever, helped by gzip) OOM the app during validation. Real
// skill files are a few KB; 1M chars is generous. Same for imported scripts.
private const val MAX_SKILL_MD_CHARS = 1_000_000
private const val MAX_SKILL_SCRIPT_CHARS = 2_000_000

/** Reads at most [maxChars] chars; throws instead of truncating silently. */
internal fun readTextBounded(reader: Reader, maxChars: Int): String {
  val buffer = CharArray(8192)
  val out = StringBuilder()
  while (true) {
    val read = reader.read(buffer)
    if (read < 0) break
    if (out.length + read > maxChars) {
      throw IOException("File is too large (over $maxChars characters)")
    }
    out.append(buffer, 0, read)
  }
  return out.toString()
}

/**
 * Skill scripts are flat files in the skill's scripts/ directory (that is how
 * they are saved and listed). The script name in a runJs tool call comes from
 * the model, so a name like "../../other-skill/scripts/index.html" would run
 * another skill's script while this skill's secret is passed to it, and
 * "?"/"#"/"%" would smuggle a query/fragment or an encoded traversal into the
 * URL. Only a plain file name is accepted.
 */
internal fun isSafeSkillScriptName(scriptName: String): Boolean =
  scriptName.isNotEmpty() &&
    scriptName != "." &&
    scriptName != ".." &&
    scriptName.none { it == '/' || it == '\\' || it == '?' || it == '#' || it == '%' }

/**
 * A relative webview asset path returned by a skill must stay inside that
 * skill's own assets/ directory: "../" segments would point the webview at
 * another skill's files. Percent-encoded dot segments ("%2e%2e", ".%2e")
 * must be rejected too: the check above only saw the raw segment, but URL
 * normalization in the WebView collapses "%2e%2e/" to "../" before loading,
 * and an encoded slash/backslash ("%2f"/"%5c") decodes to a separator when
 * the asset loader resolves the path, so both escaped the assets/ folder.
 * Only the path part is inspected; an encoded label in the query string
 * (e.g. "webview.html?label=a%2Fb") stays legitimate.
 */
internal fun isSafeSkillAssetPath(path: String): Boolean {
  if (path.isEmpty() || path.startsWith("/")) return false
  val pathPart = path.substringBefore('?').substringBefore('#')
  return pathPart.split('/').none { segment ->
    val decoded =
      segment
        .replace("%2e", ".", ignoreCase = true)
        .replace("%2f", "/", ignoreCase = true)
        .replace("%5c", "\\", ignoreCase = true)
    decoded == ".." || decoded.contains('/') || decoded.contains('\\')
  }
}

val TRYOUT_CHIPS: List<SkillTryOutChip> =
  listOf(
    SkillTryOutChip(
      icon = Icons.Outlined.Map,
      labelRes = R.string.skill_chip_interactive_map_label,
      promptRes = R.string.skill_chip_interactive_map_prompt,
      skillName = "interactive-map",
    ),
    SkillTryOutChip(
      icon = Icons.Outlined.Notifications,
      labelRes = R.string.skill_chip_schedule_reminder_label,
      promptRes = R.string.skill_chip_schedule_reminder_prompt,
      skillName = "schedule-notification",
    ),
    SkillTryOutChip(
      icon = Icons.Outlined.SentimentVerySatisfied,
      labelRes = R.string.skill_chip_track_mood_label,
      promptRes = R.string.skill_chip_track_mood_prompt,
      skillName = "mood-tracker",
    ),
    SkillTryOutChip(
      icon = Icons.Outlined.Lightbulb,
      labelRes = R.string.skill_chip_learn_something_new_label,
      promptRes = R.string.skill_chip_learn_something_new_prompt,
      skillName = "learn-something-new",
    ),
    SkillTryOutChip(
      icon = Icons.Outlined.LocalLibrary,
      labelRes = R.string.skill_chip_query_wikipedia_label,
      promptRes = R.string.skill_chip_query_wikipedia_prompt,
      skillName = "query-wikipedia",
    ),
    SkillTryOutChip(
      icon = Icons.Outlined.QrCode,
      labelRes = R.string.skill_chip_generate_qr_code_label,
      promptRes = R.string.skill_chip_generate_qr_code_prompt,
      skillName = "qr-code",
    ),
  )

enum class SkillSource(val sourceName: String) {
  BUILTIN("builtin"),
  FEATURED("featured"),
  REMOTE_URL("remote_url"),
  LOCAL_IMPORT("local_import"),
  UNKNOWN("unknown"),
}

enum class SkillAction(val value: String) {
  ADD("add"),
  DELETE("delete"),
  ENABLE("enable"),
  DISABLE("disable"),
  ENABLE_ALL("enable_all"),
  DISABLE_ALL("disable_all"),
}

data class SkillState(val skill: Skill)

data class SkillManagerUiState(
  val loading: Boolean = false,
  val skills: List<SkillState> = listOf(),
  val validating: Boolean = false,
  val validationError: String? = null,
  val importDirectoryUri: Uri? = null,
  val loadingSkillAllowlist: Boolean = false,
  val featuredSkills: List<AllowedSkill> = listOf(),
  val skillAllowlistError: String? = null,
)

@HiltViewModel
class SkillManagerViewModel
@Inject
constructor(
  val dataStoreRepository: DataStoreRepository,
  @ApplicationContext private val context: Context,
) : ViewModel() {
  private val _uiState = MutableStateFlow(SkillManagerUiState())
  val uiState = _uiState.asStateFlow()
  var skillLoaded = false

  init {
    if (SKILL_ALLOWLIST_URL.isNotEmpty()) {
      loadSkillAllowlist()
    }
  }

  suspend fun loadSkills() {
    if (!skillLoaded) {
      setLoading(true)
      withContext(Dispatchers.IO) {
        Log.d(TAG, "Loading skills index...")

        // 1. Load all skills from DataStore.
        val allDataStoreSkills = dataStoreRepository.getAllSkills()
        val dataStoreBuiltInSkills = allDataStoreSkills.filter { it.builtIn }
        val dataStoreCustomSkills = allDataStoreSkills.filter { !it.builtIn }
        Log.d(
          TAG,
          "data store built-in skills:\n${dataStoreBuiltInSkills.joinToString(separator = "\n") { it.name }}",
        )
        Log.d(
          TAG,
          "data store custom skills:\n${dataStoreCustomSkills.joinToString(separator = "\n") { it.name }}",
        )

        // 2. Keep track of the selection state of existing built-in skills.
        val builtInSelectionMap = dataStoreBuiltInSkills.associate {
          it.name to Pair(it.selected, it.userModifiedSelection)
        }
        Log.d(TAG, "data store built-in skills selection map: $builtInSelectionMap")

        // 3. Read and parse SKILL.md files from assets/skills directories.
        val builtInSkills = loadBuiltInSkills(context, builtInSelectionMap, DEFAULT_DISABLED_SKILLS)
        Log.d(
          TAG,
          "Final built-in skills:\n${builtInSkills.joinToString(separator = "\n") { "${it.name}(${it.selected})" }}",
        )

        // 4. Combine the updated built-in skills with the existing custom skills.
        val finalSkills = builtInSkills.toMutableList()
        for (customSkill in dataStoreCustomSkills) {
          if (!finalSkills.any { it.name == customSkill.name }) {
            finalSkills.add(customSkill)
          } else {
            // A name collision (e.g. an app update added a built-in skill with the
            // same name as a user's custom skill, or duplicate custom records)
            // must not silently delete the custom skill: step 5 writes finalSkills
            // back to the DataStore, so dropping it here loses it permanently.
            // Keep it under a unique suffixed name instead; its files are still
            // found via importDirName.
            val takenNames =
              finalSkills.map { it.name }.toSet() + dataStoreCustomSkills.map { it.name }
            var suffix = 1
            var uniqueName = "${customSkill.name}-custom"
            while (uniqueName in takenNames) {
              suffix++
              uniqueName = "${customSkill.name}-custom-$suffix"
            }
            Log.w(
              TAG,
              "Custom skill '${customSkill.name}' collides with an existing skill; " +
                "keeping it as '$uniqueName'.",
            )
            finalSkills.add(customSkill.toBuilder().setName(uniqueName).build())
          }
        }

        // 5. Update the DataStore with the combined list of skills.
        dataStoreRepository.setSkills(finalSkills)

        // 6. Update UI State with the final set of skills.
        _uiState.update { currentState ->
          currentState.copy(skills = finalSkills.map { SkillState(skill = it) })
        }

        setLoading(false)
        skillLoaded = true
      }
    }
  }

  private fun loadSkillAllowlist() {
    _uiState.update { it.copy(loadingSkillAllowlist = true, skillAllowlistError = null) }
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val url = SKILL_ALLOWLIST_URL
        Log.d(TAG, "Fetching skill allowlist from: $url")
        val result =
          getJsonResponse<SkillAllowlist>(url)
            ?: throw Exception("Failed to fetch or parse JSON from $url")

        val allowlist = result.jsonObj
        Log.d(TAG, "Successfully loaded ${allowlist.featuredSkills.size} featured skills.")

        _uiState.update { currentState ->
          currentState.copy(
            loadingSkillAllowlist = false,
            featuredSkills = allowlist.featuredSkills,
          )
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error loading skill allowlist", e)
        _uiState.update { currentState ->
          currentState.copy(
            loadingSkillAllowlist = false,
            skillAllowlistError = "Failed to load skill list: ${e.message}",
          )
        }
      }
    }
  }

  fun validateAndAddSkillFromUrl(
    url: String,
    onSuccess: () -> Unit,
    onValidationError: (error: String) -> Unit,
  ) {
    setValidating(true)
    setValidationError(null)

    viewModelScope.launch(Dispatchers.IO) {
      try {
        Log.d(TAG, "Validating skill from URL: $url")

        // 1. Normalize the URL. A pasted URL often carries surrounding
        // whitespace/newlines, which made URL() throw and the approved-host
        // check miss; trailing slashes after SKILL.md (or several of them)
        // also produced ".../SKILL.md/SKILL.md". Trim first, then strip
        // trailing slashes and an optional trailing "/SKILL.md" in any order.
        // A pasted query/fragment (".../skill?plain=1", ".../skill#readme",
        // ".../SKILL.md?plain=1") must go too: appending "/SKILL.md" after it
        // put the file name inside the query/fragment, so the fetch hit the
        // directory page (or 404'd) instead of SKILL.md, and the stored base
        // URL would break every later scripts/assets lookup the same way.
        var normalizedUrl =
          url.trim().substringBefore('#').substringBefore('?').trimEnd('/')
        if (normalizedUrl.endsWith("/SKILL.md")) {
          normalizedUrl = normalizedUrl.dropLast("/SKILL.md".length).trimEnd('/')
        }
        val skillMdUrl = "$normalizedUrl/SKILL.md"
        Log.d(TAG, "Fetching SKILL.md from: $skillMdUrl")

        // 2. Read url/SKILL.md.
        val mdContent =
          try {
            val connection =
              URL(skillMdUrl).openConnection().apply {
                // No timeouts meant a stalled server hung validation forever.
                connectTimeout = 15_000
                readTimeout = 30_000
              }
            InputStreamReader(connection.getInputStream(), Charsets.UTF_8).use { reader ->
              readTextBounded(reader, MAX_SKILL_MD_CHARS)
            }
          } catch (e: Exception) {
            Log.e(TAG, "Error fetching SKILL.md from $skillMdUrl", e)
            val error = "Failed to fetch SKILL.md: ${e.message}"
            setValidationError(error)
            onValidationError(error)
            return@launch
          }

        if (mdContent.isEmpty()) {
          val error = "SKILL.md is empty at $skillMdUrl"
          setValidationError(error)
          onValidationError(error)
          return@launch
        }

        // 3. If it exists, read and convert it to proto.
        val (skillProto, errors) =
          convertSkillMdToProto(
            mdContent,
            builtIn = false,
            selected = true,
            skillUrl = normalizedUrl,
          )

        // 4. If conversion failed, report error.
        if (errors.isNotEmpty()) {
          val error = "Error parsing SKILL.md from $skillMdUrl: ${errors.joinToString(", ")}"
          setValidationError(error)
          onValidationError(error)
          return@launch
        }

        skillProto?.let { skill ->
          // 5. Check if the name already exists. If so, report error.
          if (_uiState.value.skills.any { curSkill -> curSkill.skill.name == skill.name }) {
            val error = "A skill with the name '${skill.name}' already exists."
            setValidationError(error)
            onValidationError(error)
            return@launch
          }

          // 6. Add to ui states and data store.
          addSkill(skill = skill, addToDataStore = true)
          Log.d(TAG, "Successfully added skill from URL: ${skill.name}")
          firebaseAnalytics?.logEvent(
            SimorghEvent.SKILL_MANAGEMENT.id,
            getSkillLoggingParams(skill).apply { putString("action", SkillAction.ADD.value) },
          )
          onSuccess()
        }
      } finally {
        setValidating(false)
      }
    }
  }

  /**
   * Checks if a local skill with the given [directoryUri] already exists in the app's internal
   * storage.
   */
  fun checkLocalSkillExisted(directoryUri: Uri): Boolean {
    val originalImportDirName = getDisplayName(context, directoryUri)
    if (originalImportDirName.isEmpty()) {
      return false
    }
    val destDir = getSkillDestinationDir(originalImportDirName)
    return destDir.exists()
  }

  /**
   * Checks if a built-in skill with the same name as the skill defined in the provided
   * [directoryUri]'s SKILL.md file already exists.
   */
  fun checkBuiltInSkillExistedForImportedSkill(directoryUri: Uri): Boolean {
    Log.d(TAG, "Checking built-in skill existed for imported skill: $directoryUri")

    val rootFile = DocumentFile.fromTreeUri(context, directoryUri)
    val skillMdFile = rootFile?.findFile("SKILL.md")

    if (skillMdFile == null || !skillMdFile.exists()) {
      Log.w(TAG, "SKILL.md not found in the selected directory for built-in check.")
      return false
    }

    val mdContent =
      try {
        context.contentResolver.openInputStream(skillMdFile.uri)?.use { inputStream ->
          inputStream.bufferedReader().use { readTextBounded(it, MAX_SKILL_MD_CHARS) }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error reading SKILL.md for built-in check", e)
        return false
      } ?: ""

    if (mdContent.isEmpty()) {
      Log.w(TAG, "SKILL.md is empty for built-in check.")
      return false
    }

    val (skillProto, errors) = convertSkillMdToProto(mdContent, builtIn = false, selected = false)

    if (errors.isNotEmpty() || skillProto == null) {
      Log.w(TAG, "Error parsing SKILL.md for built-in check: ${errors.joinToString(", ")}")
      return false
    }

    val importedSkillName = skillProto.name
    return _uiState.value.skills.any { it.skill.builtIn && it.skill.name == importedSkillName }
  }

  fun validateAndAddSkillFromLocalImport(
    onSuccess: () -> Unit,
    onValidationError: (error: String) -> Unit,
  ) {
    // Set validation state to true and clear any previous errors.
    setValidating(true)
    setValidationError(null)

    val directoryUri = _uiState.value.importDirectoryUri
    if (directoryUri == null) {
      setValidating(false)
      val error = "No directory URI set."
      setValidationError(error)
      onValidationError(error)
      return
    }

    viewModelScope.launch(Dispatchers.IO) {
      try {
        Log.d(TAG, "Validating skill from directory URI: $directoryUri")

        // Get the DocumentFile representing the selected directory
        val rootFile = DocumentFile.fromTreeUri(context, directoryUri)

        // Find the SKILL.md file within that directory
        val skillMdFile = rootFile?.findFile("SKILL.md")

        if (skillMdFile == null || !skillMdFile.exists()) {
          val error = "SKILL.md not found in the selected directory."
          setValidationError(error)
          onValidationError(error)
          return@launch
        }

        // Read the content using the correctly resolved URI
        val mdContent =
          try {
            context.contentResolver.openInputStream(skillMdFile.uri)?.use { inputStream ->
              inputStream.bufferedReader().use { readTextBounded(it, MAX_SKILL_MD_CHARS) }
            }
          } catch (e: Exception) {
            Log.e(TAG, "Error reading SKILL.md", e)
            val error = "Failed to read SKILL.md: ${e.message}"
            setValidationError(error)
            onValidationError(error)
            return@launch
          } ?: ""

        val (skillProto, errors) =
          convertSkillMdToProto(mdContent, builtIn = false, selected = true)

        if (errors.isNotEmpty()) {
          val error = "Error parsing SKILL.md: ${errors.joinToString(", ")}"
          setValidationError(error)
          onValidationError(error)
          return@launch
        }

        skillProto?.let {
          // Successfully parsed the skill. Add the directory name.
          val originalImportDirName = getDisplayName(context, directoryUri)
          val destDir = getSkillDestinationDir(originalImportDirName)
          val newImportDirName = destDir.relativeTo(context.filesDir).path

          // Check for a name conflict BEFORE deleting anything. Replacing the skill
          // that already lives in destDir is allowed (the UI confirmed it); a same-name
          // skill from elsewhere is an error and must not destroy the existing one.
          val existingSkill =
            _uiState.value.skills.firstOrNull { it.skill.name == skillProto.name }?.skill
          if (existingSkill != null && existingSkill.importDirName != newImportDirName) {
            setValidating(false)
            val error = "A skill with the name '${skillProto.name}' already exists."
            setValidationError(error)
            onValidationError(error)
            return@launch
          }

          // The destination folder may belong to a different skill (folder name is
          // independent of the SKILL.md name); deleting it would break that skill.
          val folderOwner =
            _uiState.value.skills.firstOrNull {
              it.skill.importDirName == newImportDirName && it.skill.name != skillProto.name
            }
          if (folderOwner != null) {
            setValidating(false)
            val error =
              "The folder is already used by skill '${folderOwner.skill.name}'."
            setValidationError(error)
            onValidationError(error)
            return@launch
          }

          // Remove the replaced skill synchronously (we are on Dispatchers.IO).
          // deleteSkill() would do this in a separate async launch whose
          // deleteRecursively()/DataStore delete could run after the copy/add below
          // and wipe the freshly imported files or the new DataStore entry.
          if (existingSkill != null) {
            _uiState.update { currentState ->
              currentState.copy(
                skills = currentState.skills.filter { it.skill.name != skillProto.name }
              )
            }
            dataStoreRepository.deleteSkill(skillProto.name)
          }
          if (destDir.exists()) {
            Log.d(TAG, "Destination directory already exists, deleting: ${destDir.path}")
            destDir.deleteRecursively()
          }
          destDir.mkdirs()

          val sourceDocumentFile = DocumentFile.fromTreeUri(context, directoryUri)
          if (sourceDocumentFile == null) {
            Log.e(TAG, "Failed to get DocumentFile from URI: $directoryUri")
            val error = "Failed to access the selected directory."
            setValidationError(error)
            onValidationError(error)
            return@launch
          }

          // Recursive function to copy a DocumentFile to a File
          fun copyDocumentFile(source: DocumentFile, dest: File) {
            if (source.isDirectory) {
              dest.mkdirs()
              for (child in source.listFiles()) {
                // A document provider can return a null or path-like name; never let
                // it crash the import or write outside the destination directory.
                val childName = child.name
                if (
                  childName.isNullOrEmpty() ||
                    childName == "." ||
                    childName == ".." ||
                    childName.contains('/') ||
                    childName.contains('\\')
                ) {
                  Log.w(TAG, "Skipping imported file with unsafe name: $childName")
                  continue
                }
                copyDocumentFile(child, File(dest, childName))
              }
            } else if (source.isFile) {
              try {
                Log.d(TAG, "Copying file ${source.name} to ${dest.path}")
                context.contentResolver.openInputStream(source.uri)?.use { inputStream ->
                  dest.outputStream().use { outputStream -> inputStream.copyTo(outputStream) }
                }
              } catch (e: Exception) {
                Log.e(TAG, "Error copying file ${source.name} to ${dest.path}", e)
                // Log error but don't block the whole process for now.
              }
            }
          }

          // Start copying from the root of the selected directory
          copyDocumentFile(sourceDocumentFile, destDir)

          // Update the skill proto with the new import directory name.
          val skillWithDir = it.toBuilder().setImportDirName(newImportDirName).build()
          addSkill(skill = skillWithDir, addToDataStore = true)
          Log.d(TAG, "Successfully added skill from local import: ${skillWithDir.name}")
          firebaseAnalytics?.logEvent(
            SimorghEvent.SKILL_MANAGEMENT.id,
            getSkillLoggingParams(skillWithDir).apply { putString("action", SkillAction.ADD.value) },
          )
          onSuccess()
        }
          ?: run {
            // Should not happen if errors is empty, but good to handle.
            val error = "Unknown error during SKILL.md conversion."
            setValidationError(error)
            onValidationError(error)
          }
      } finally {
        setValidating(false)
        setImportDirectoryUri(null)
      }
    }
  }

  fun setLoading(loading: Boolean) {
    _uiState.update { currentState -> currentState.copy(loading = loading) }
  }

  fun setValidating(validating: Boolean) {
    _uiState.update { currentState -> currentState.copy(validating = validating) }
  }

  fun setValidationError(error: String?) {
    _uiState.update { currentState -> currentState.copy(validationError = error) }
  }

  fun setImportDirectoryUri(uri: Uri?) {
    _uiState.update { currentState -> currentState.copy(importDirectoryUri = uri) }
  }

  fun addSkill(skill: Skill, addToDataStore: Boolean) {
    Log.d(TAG, "Adding skill: $skill")

    // Update state.
    _uiState.update { currentState ->
      val newSkillState = SkillState(skill = skill)
      if (skill.builtIn) {
        currentState.copy(skills = currentState.skills + newSkillState)
      } else {
        val firstCustomIndex = currentState.skills.indexOfFirst { !it.skill.builtIn }
        val newSkills =
          if (firstCustomIndex == -1) {
            currentState.skills + newSkillState
          } else {
            currentState.skills.toMutableList().apply { add(firstCustomIndex, newSkillState) }
          }
        currentState.copy(skills = newSkills)
      }
    }

    if (addToDataStore) {
      // Add skill to data store.
      viewModelScope.launch(Dispatchers.IO) { dataStoreRepository.addSkill(skill) }
    }
  }

  fun deleteSkill(name: String) {
    // Locate the skill to be deleted.
    val skill = _uiState.value.skills.firstOrNull { it.skill.name == name }?.skill
    if (skill == null) {
      return
    }

    val loggingParams = getSkillLoggingParams(skill)
    Log.d(
      TAG,
      "Analytics: skill_management, action=${SkillAction.DELETE.value}, params=$loggingParams",
    )
    firebaseAnalytics?.logEvent(
      SimorghEvent.SKILL_MANAGEMENT.id,
      loggingParams.apply { putString("action", SkillAction.DELETE.value) },
    )

    // Update state.
    _uiState.update { currentState ->
      currentState.copy(skills = currentState.skills.filter { it.skill.name != name })
    }

    viewModelScope.launch(Dispatchers.IO) {
      // Delete imported files from file system.
      if (skill.importDirName.isNotEmpty()) {
        try {
          // importDirName is persisted data; never delete outside the files dir.
          resolveInsideFilesDir(skill.importDirName)?.deleteRecursively()
            ?: Log.w(TAG, "Refusing to delete outside files dir: ${skill.importDirName}")
        } catch (e: Exception) {
          Log.w(TAG, "Failed to delete skill directory: ${skill.importDirName}", e)
        }
      }

      // Delete skill from data store.
      dataStoreRepository.deleteSkill(name)

      // Delete the stored secret too: it is keyed by skill name, so leaving
      // it meant the API key stayed on disk forever and a same-named skill
      // added later (possibly a different, untrusted one from a URL) silently
      // inherited it -- runJs passes a saved secret to the script without
      // ever prompting.
      dataStoreRepository.deleteSecret(key = getSkillSecretKey(skillName = name))
    }
  }

  fun deleteSkills(names: Set<String>) {
    val skillsToDelete =
      _uiState.value.skills.filter { names.contains(it.skill.name) }.map { it.skill }
    if (skillsToDelete.isEmpty()) {
      return
    }

    for (skill in skillsToDelete) {
      val loggingParams = getSkillLoggingParams(skill)
      Log.d(
        TAG,
        "Analytics: skill_management, action=${SkillAction.DELETE.value}, params=$loggingParams",
      )
      firebaseAnalytics?.logEvent(
        SimorghEvent.SKILL_MANAGEMENT.id,
        loggingParams.apply { putString("action", SkillAction.DELETE.value) },
      )
    }

    // Update state.
    _uiState.update { currentState ->
      currentState.copy(skills = currentState.skills.filter { !names.contains(it.skill.name) })
    }

    viewModelScope.launch(Dispatchers.IO) {
      // Delete all imported files from file system.
      for (skill in skillsToDelete) {
        if (skill.importDirName.isNotEmpty()) {
          try {
            resolveInsideFilesDir(skill.importDirName)?.deleteRecursively()
              ?: Log.w(TAG, "Refusing to delete outside files dir: ${skill.importDirName}")
          } catch (e: Exception) {
            Log.w(TAG, "Failed to delete skill directory: ${skill.importDirName}", e)
          }
        }
      }

      // Delete skills from data store.
      dataStoreRepository.deleteSkills(names)

      // Same secret cleanup as deleteSkill, for every deleted name.
      for (name in names) {
        dataStoreRepository.deleteSecret(key = getSkillSecretKey(skillName = name))
      }
    }
  }

  fun setSkillSelected(skill: SkillState, selected: Boolean) {
    // Update state.
    val updatedSkill = skill.skill.toBuilder().setSelected(selected).build()

    firebaseAnalytics?.logEvent(
      SimorghEvent.SKILL_MANAGEMENT.id,
      getSkillLoggingParams(skill.skill).apply {
        putString("action", if (selected) SkillAction.ENABLE.value else SkillAction.DISABLE.value)
      },
    )
    val updatedSkills =
      _uiState.value.skills.map { curSkill ->
        if (curSkill.skill.name == skill.skill.name) {
          SkillState(skill = updatedSkill)
        } else {
          curSkill
        }
      }
    _uiState.update { currentState -> currentState.copy(skills = updatedSkills) }

    // Update data store.
    viewModelScope.launch(Dispatchers.IO) {
      dataStoreRepository.setSkillSelected(skill.skill, selected)
    }
  }

  fun setAllSkillsSelected(selected: Boolean) {
    // Update state.
    _uiState.update { currentState ->
      val updatedSkills =
        currentState.skills.map { skillState ->
          SkillState(skill = skillState.skill.toBuilder().setSelected(selected).build())
        }
      currentState.copy(skills = updatedSkills)
    }

    Log.d(
      TAG,
      "Analytics: skill_management, action=${if (selected) SkillAction.ENABLE_ALL.value else SkillAction.DISABLE_ALL.value}",
    )
    firebaseAnalytics?.logEvent(
      SimorghEvent.SKILL_MANAGEMENT.id,
      Bundle().apply {
        putString(
          "action",
          if (selected) SkillAction.ENABLE_ALL.value else SkillAction.DISABLE_ALL.value,
        )
      },
    )

    // Update data store.
    viewModelScope.launch(Dispatchers.IO) { dataStoreRepository.setAllSkillsSelected(selected) }
  }

  fun getSelectedSkills(): List<Skill> {
    return _uiState.value.skills.filter { it.skill.selected }.map { it.skill }
  }

  fun getSkill(name: String): Skill? {
    return _uiState.value.skills.firstOrNull { it.skill.name == name }?.skill
  }

  fun getJsSkillUrl(skillName: String, scriptName: String): String? {
    val safeScriptName = scriptName.trim()
    // Empty is allowed: the skill tester loads the scripts/ directory itself.
    if (safeScriptName.isNotEmpty() && !isSafeSkillScriptName(safeScriptName)) {
      Log.w(TAG, "Rejecting unsafe skill script name: $scriptName")
      return null
    }
    val skill = getSkill(name = skillName) ?: return null
    var baseUrl = ""
    // Construct a local URL for imported skill and built-in skills.
    if (skill.importDirName.isNotEmpty()) {
      baseUrl = "$LOCAL_URL_BASE/${skill.importDirName}"
    }
    // Use skill.skillUrl if set.
    else if (skill.skillUrl.isNotEmpty()) {
      baseUrl = skill.skillUrl
    }
    if (baseUrl.isEmpty()) {
      return null
    }
    return "$baseUrl/scripts/$safeScriptName"
  }

  fun getJsSkillWebviewUrl(skillName: String, url: String): String {
    // A blank url (skill returned webview:{} or only spaces) is not a page:
    // it used to resolve to ".../assets/ " and render a blank webview
    // bubble. Trim like getJsSkillUrl trims the script name, and report
    // blank as "" so callers can skip showing anything.
    val trimmedUrl = url.trim()
    if (trimmedUrl.isEmpty()) return ""
    val skill = getSkill(name = skillName) ?: return trimmedUrl

    // Return the url if it is an absolute http(s) url. A bare "http" prefix
    // check also matched relative asset names like "http-guide.html".
    if (trimmedUrl.startsWith("http://") || trimmedUrl.startsWith("https://")) {
      return trimmedUrl
    }
    if (!isSafeSkillAssetPath(trimmedUrl)) {
      Log.w(TAG, "Rejecting unsafe skill webview asset path: $url")
      return ""
    }

    var baseUrl = ""
    // Construct a local URL for imported skill.
    if (skill.importDirName.isNotEmpty()) {
      baseUrl = "$LOCAL_URL_BASE/${skill.importDirName}"
    }
    // Use skill.skillUrl if set.
    else if (skill.skillUrl.isNotEmpty()) {
      baseUrl = skill.skillUrl
    }
    if (baseUrl.isEmpty()) {
      return trimmedUrl
    }
    return "$baseUrl/assets/$trimmedUrl"
  }

  fun getSelectedSkillsNamesAndDescriptions(): String {
    return this.getSelectedSkills().joinToString("\n") { skill ->
      "- ${skill.name}: ${skill.description}"
    }
  }

  /** Saves or updates a custom skill. */
  fun saveSkillEdit(
    index: Int,
    name: String,
    description: String,
    instructions: String,
    scriptsContent: Map<String, String>,
    onSuccess: () -> Unit,
    onError: (error: String) -> Unit,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        Log.d(TAG, "saveSkillEdit: $name")

        val isNewSkill = index < 0 || index >= _uiState.value.skills.size

        if (isNewSkill) {
          Log.d(TAG, "Saving new skill: $name")

          // Check for a name conflict against the normalized name, which is
          // what actually gets stored: checking the raw input let "qr code"
          // (or "qr/code") create a second skill named "qr-code" next to the
          // built-in/URL one, after which select/delete/load by name hit
          // both records. The directory check below only caught owners of
          // skills/<name>, not built-in or URL skills.
          val normalizedName = normalizeSkillDirName(name)
          if (_uiState.value.skills.any { it.skill.name == normalizedName }) {
            val error = "A skill with the name '${normalizedName}' already exists."
            Log.w(TAG, error)
            onError(error)
            return@launch
          }
          val skillDestDir = context.filesDir.resolve("skills/${normalizedName}")
          val scriptDestDir = File(skillDestDir, "scripts")
          // The folder name of an imported skill is independent of its skill name, so
          // skills/<name> may belong to a different existing skill. Never delete that.
          val destRelativePath = skillDestDir.relativeTo(context.filesDir).path
          if (_uiState.value.skills.any { it.skill.importDirName == destRelativePath }) {
            val error = "A skill directory already exists for '${normalizedName}'."
            Log.w(TAG, error)
            onError(error)
            return@launch
          }
          // If the directory exists from a previous failed attempt, clear it.
          if (skillDestDir.exists()) {
            Log.w(
              TAG,
              "Skill destination directory already exists for new skill: ${skillDestDir.path}, deleting.",
            )
            skillDestDir.deleteRecursively()
          }

          // Create directories
          skillDestDir.mkdirs()
          scriptDestDir.mkdirs()
          val skillMdFile = File(skillDestDir, "SKILL.md")

          // Write SKILL.md
          writeSkillMd(skillMdFile, normalizedName, description, instructions)

          // Save scripts
          saveScripts(scriptDestDir, scriptsContent)

          // Create and add new skill proto
          val newSkill =
            Skill.newBuilder()
              .setName(normalizedName)
              .setDescription(description)
              .setInstructions(instructions)
              .setBuiltIn(false)
              .setSelected(true)
              .setSkillUrl("")
              .setImportDirName(skillDestDir.relativeTo(context.filesDir).path)
              .build()
          addSkill(newSkill, addToDataStore = true)
          onSuccess()
        } else {
          Log.d(TAG, "Saving skill edit: $name")

          // Editing existing skill
          val existingSkillState = _uiState.value.skills[index]
          val existingSkill = existingSkillState.skill

          val oldName = existingSkill.name
          val normalizedNewName = normalizeSkillDirName(name)

          if (existingSkill.builtIn) {
            onError("Cannot edit built-in skills.")
            return@launch
          }

          val isRename = oldName != normalizedNewName
          // Without a rename, edits must go to the skill's real directory. An imported
          // skill's folder name (importDirName) can differ from its skill name, and
          // loadSkillScriptsContent()/getJsSkillUrl() read from importDirName, so
          // writing to skills/<name> would silently lose the edit (or overwrite a
          // different skill that owns that folder).
          val newSkillDestDir =
            if (!isRename && existingSkill.importDirName.isNotEmpty()) {
              context.filesDir.resolve(existingSkill.importDirName)
            } else {
              context.filesDir.resolve("skills/${normalizedNewName}")
            }
          val newScriptDestDir = File(newSkillDestDir, "scripts")
          val newSkillMdFile = File(newSkillDestDir, "SKILL.md")

          var updatedImportDirName = existingSkill.importDirName

          if (isRename) {
            Log.d(TAG, "Renaming skill from $oldName to $normalizedNewName")

            // Check for name conflict with the new name
            if (_uiState.value.skills.any { it.skill.name == normalizedNewName }) {
              val error = "A skill with the name '${normalizedNewName}' already exists."
              Log.w(TAG, error)
              onError(error)
              return@launch
            }

            val oldSkillDestDir = context.filesDir.resolve(existingSkill.importDirName)
            // The target folder may belong to another skill (folder names are
            // independent of skill names) or be left over; renaming onto it would
            // fail obscurely or destroy its files.
            if (
              newSkillDestDir.exists() &&
                newSkillDestDir.canonicalFile != oldSkillDestDir.canonicalFile
            ) {
              val error = "A skill directory already exists for '${normalizedNewName}'."
              Log.w(TAG, error)
              onError(error)
              return@launch
            }
            if (existingSkill.importDirName.isNotEmpty() && oldSkillDestDir.exists()) {
              Log.d(
                TAG,
                "Renaming directory from ${oldSkillDestDir.path} to ${newSkillDestDir.path}",
              )
              if (!oldSkillDestDir.renameTo(newSkillDestDir)) {
                val error =
                  "Failed to rename skill directory from ${oldSkillDestDir.name} to ${newSkillDestDir.name}."
                Log.e(TAG, error)
                onError(error)
                return@launch
              }
              updatedImportDirName = newSkillDestDir.relativeTo(context.filesDir).path
            } else {
              Log.w(TAG, "Old skill directory not found: ${oldSkillDestDir.path}")
              // If the old directory doesn't exist, create the new one.
              newSkillDestDir.mkdirs()
            }
            // Point the record at the directory we are about to write to, also when
            // the old directory was missing (previously it kept the stale path).
            updatedImportDirName = newSkillDestDir.relativeTo(context.filesDir).path
          } else if (existingSkill.importDirName.isEmpty()) {
            // Skill had no local directory yet (e.g. added from a URL): adopt the
            // directory we write to so scripts/URL lookups find it afterwards, unless
            // that folder already belongs to a different skill.
            val destRelativePath = newSkillDestDir.relativeTo(context.filesDir).path
            if (
              _uiState.value.skills.any {
                it.skill.name != oldName && it.skill.importDirName == destRelativePath
              }
            ) {
              val error = "A skill directory already exists for '${normalizedNewName}'."
              Log.w(TAG, error)
              onError(error)
              return@launch
            }
            updatedImportDirName = destRelativePath
          }

          // writeSkillMd() does not create parent directories.
          newSkillDestDir.mkdirs()

          // Update SKILL.md
          writeSkillMd(newSkillMdFile, normalizedNewName, description, instructions)

          // Update scripts. saveScripts() clears the directory itself;
          // deleting it recursively here first would also destroy a script
          // that could not be loaded into the editor (too large/unreadable)
          // before saveScripts() gets the chance to preserve it. Only a
          // skill that already owned this directory gets preservation: a
          // URL skill adopting a leftover folder must not inherit its files.
          saveScripts(
            newScriptDestDir,
            scriptsContent,
            preserveUnreadable = existingSkill.importDirName.isNotEmpty(),
          )

          // Update skill proto in state and data store
          val updatedSkill =
            existingSkill
              .toBuilder()
              .setName(normalizedNewName)
              .setDescription(description)
              .setInstructions(instructions)
              .setImportDirName(updatedImportDirName)
              .build()

          // Update state
          _uiState.update { currentState ->
            val updatedSkillsList =
              currentState.skills.mapIndexed { i, skillState ->
                if (i == index) SkillState(skill = updatedSkill) else skillState
              }
            currentState.copy(skills = updatedSkillsList)
          }

          // Update data store
          updateSkillInDataStore(oldName, updatedSkill)

          // The secret is keyed by skill name: migrate it on rename instead
          // of orphaning it under the old name (where a future same-named
          // skill would silently inherit it) and re-prompting under the new.
          if (isRename) {
            val savedSecret =
              dataStoreRepository.readSecret(key = getSkillSecretKey(skillName = oldName))
            if (!savedSecret.isNullOrEmpty()) {
              dataStoreRepository.saveSecret(
                key = getSkillSecretKey(skillName = normalizedNewName),
                value = savedSecret,
              )
            }
            dataStoreRepository.deleteSecret(key = getSkillSecretKey(skillName = oldName))
          }
          onSuccess()
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error saving skill edit", e)
        onError("Failed to save skill: ${e.message}")
      }
    }
  }

  /** Loads the content of skill scripts from the local file system. */
  fun loadSkillScriptsContent(skill: Skill, onDone: (Map<String, String>) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      if (skill.importDirName.isEmpty()) {
        Log.d(TAG, "Skill ${skill.name} has no import directory, returning empty scripts.")
        withContext(Dispatchers.Default) { onDone(emptyMap()) }
        return@launch
      }

      val skillDir = context.filesDir.resolve(skill.importDirName)
      val scriptDir = File(skillDir, "scripts")

      if (!scriptDir.exists() || !scriptDir.isDirectory) {
        Log.w(TAG, "Script directory not found for skill ${skill.name}: ${scriptDir.path}")
        withContext(Dispatchers.Default) { onDone(emptyMap()) }
        return@launch
      }

      val scriptsContent = mutableMapOf<String, String>()
      for (file in scriptDir.listFiles() ?: emptyArray()) {
        if (file.isFile && (file.name.endsWith(".html") || file.name.endsWith(".js"))) {
          try {
            val content = file.bufferedReader().use { readTextBounded(it, MAX_SKILL_SCRIPT_CHARS) }
            scriptsContent[file.name] = content
            Log.d(TAG, "Loaded script ${file.name} for skill ${skill.name}")
          } catch (e: Exception) {
            // Omit the entry instead of an empty-string placeholder: "" is
            // indistinguishable from a genuinely empty script, so saving an
            // unrelated edit (e.g. the description) rewrote a too-large or
            // unreadable script -- a bundled index.html over the read cap is
            // realistic for an imported skill -- as an empty file and broke
            // the skill. saveScripts() preserves on-disk scripts that are
            // absent from the map and still cannot be read.
            Log.e(TAG, "Error reading script file ${file.name} for skill ${skill.name}", e)
          }
        }
      }
      withContext(Dispatchers.Default) { onDone(scriptsContent) }
    }
  }

  /** Deletes a specific script file associated with a locally imported skill. */
  fun deleteSkillScript(skill: Skill, scriptName: String) {
    if (skill.importDirName.isEmpty()) {
      Log.d(TAG, "Skill ${skill.name} is not locally imported, cannot delete script.")
      return
    }

    if (!isSafeSkillScriptName(scriptName)) {
      Log.w(TAG, "Rejecting unsafe script name for delete: $scriptName")
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      val skillDir = context.filesDir.resolve(skill.importDirName)
      val scriptDir = File(skillDir, "scripts")
      val scriptFile = File(scriptDir, scriptName)

      if (scriptFile.exists()) {
        try {
          if (scriptFile.delete()) {
            Log.d(TAG, "Successfully deleted script: ${scriptFile.path}")
          } else {
            Log.w(TAG, "Failed to delete script: ${scriptFile.path}")
          }
        } catch (e: Exception) {
          Log.e(TAG, "Error deleting script ${scriptFile.path}", e)
        }
      } else {
        Log.d(TAG, "Script file not found, ignoring delete: ${scriptFile.path}")
      }
    }
  }

  /** Checks if a skill with the given [skillName] is currently selected. */
  fun isSkillSelected(skillName: String): Boolean {
    return _uiState.value.skills.firstOrNull { it.skill.name == skillName }?.skill?.selected == true
  }

  private fun writeSkillMd(
    skillMdFile: File,
    name: String,
    description: String,
    instructions: String,
  ) {
    Log.d(TAG, "Writing skill.md: ${skillMdFile.path}")
    val mdContent =
      """
    ---
    name: $name
    description: $description
    ---

    $instructions
    """
        .trimIndent()
    skillMdFile.writeText(mdContent)
  }

  private fun saveScripts(
    scriptDestDir: File,
    scriptsContent: Map<String, String>,
    preserveUnreadable: Boolean = false,
  ) {
    // A corrupt import can leave "scripts" as a plain file; the old
    // deleteRecursively() in the edit path removed it before recreating
    // the directory, so keep that recovery here.
    if (scriptDestDir.isFile) scriptDestDir.delete()
    scriptDestDir.mkdirs() // Ensure directory exists

    // Clear existing files in the script directory, except a script that
    // is absent from the editor map and still cannot be read back (over
    // the load cap or unreadable): it was omitted by
    // loadSkillScriptsContent(), not deleted by the user -- an explicit
    // delete removes the file immediately, and a readable file absent
    // from the map is cleared as before.
    scriptDestDir.listFiles()?.forEach { existing ->
      val keep =
        preserveUnreadable &&
          existing.isFile &&
          (existing.name.endsWith(".html") || existing.name.endsWith(".js")) &&
          existing.name !in scriptsContent &&
          try {
            existing.bufferedReader().use { readTextBounded(it, MAX_SKILL_SCRIPT_CHARS) }
            false
          } catch (e: Exception) {
            Log.w(TAG, "Preserving unreadable script ${existing.name} during skill edit save", e)
            true
          }
      if (!keep) {
        if (existing.isDirectory) existing.deleteRecursively() else existing.delete()
      }
    }

    for ((scriptName, content) in scriptsContent) {
      if (!isSafeSkillScriptName(scriptName)) {
        Log.w(TAG, "Skipping script with unsafe name: $scriptName")
        continue
      }
      val scriptFile = File(scriptDestDir, scriptName)
      Log.d(TAG, "Saving script: ${scriptFile.path}")
      try {
        scriptFile.writeText(content)
        Log.d(TAG, "Saved script: ${scriptFile.path}")
      } catch (e: Exception) {
        Log.e(TAG, "Error saving script ${scriptName} to ${scriptFile.path}", e)
      }
    }
  }

  private fun updateSkillInDataStore(oldName: String, updatedSkill: Skill) {
    // Transform inside updateData, not read-map-write: delete/toggle/add run
    // on Dispatchers.IO too, and a stale snapshot written back here
    // resurrected deleted skills (files already deleted), reverted fresh
    // toggles, and dropped newly added skills from disk.
    dataStoreRepository.updateSkills { allSkills ->
      allSkills.map { if (it.name == oldName) updatedSkill else it }
    }
  }

  private fun getSkillSource(skill: Skill): SkillSource {
    val isFeatured =
      skill.skillUrl.isNotEmpty() &&
        _uiState.value.featuredSkills.any { it.skillUrl == skill.skillUrl }
    return when {
      skill.builtIn -> SkillSource.BUILTIN
      isFeatured -> SkillSource.FEATURED
      skill.skillUrl.isNotEmpty() -> SkillSource.REMOTE_URL
      skill.importDirName.isNotEmpty() -> SkillSource.LOCAL_IMPORT
      else -> SkillSource.UNKNOWN
    }
  }

  /**
   * Generates a short 4-character hash to act as a stable ID. This solves the 100-character limit
   * for list logging in GA4 AND allows us to distinguish between different custom skills in
   * reports. Note: When we migrate to Cleancut or a similar service that doesn't have severe
   * character limits, we can drop the human-readable skill_name from setup events and rely purely
   * on this hash ID.
   */
  fun getSkillShortId(skill: Skill): String {
    val source = getSkillSource(skill)
    val identifier =
      when (source) {
        SkillSource.BUILTIN,
        SkillSource.FEATURED -> skill.name
        SkillSource.LOCAL_IMPORT -> skill.importDirName
        else -> skill.skillUrl
      }
    if (identifier.isEmpty()) return "xxxx"

    val prefix =
      when (source) {
        SkillSource.BUILTIN -> "b_"
        SkillSource.FEATURED -> "f_"
        SkillSource.LOCAL_IMPORT -> "l_"
        else -> "c_"
      }

    return try {
      val digest = java.security.MessageDigest.getInstance("SHA-256")
      val hashBytes = digest.digest(identifier.toByteArray())
      val hexString = hashBytes.joinToString("") { "%02x".format(it) }
      prefix + hexString.take(4)
    } catch (e: Exception) {
      prefix + "fail"
    }
  }

  /**
   * The skill name that may leave the device in analytics: the real name
   * only for built-in/featured skills, "custom_skill" for everything the
   * user added themselves (and for an unknown skill).
   */
  fun getSkillAnalyticsName(skill: Skill?): String {
    if (skill == null) return "custom_skill"
    val source = getSkillSource(skill)
    return if (source == SkillSource.BUILTIN || source == SkillSource.FEATURED) skill.name
    else "custom_skill"
  }

  private fun getSkillLoggingParams(skill: Skill): Bundle {
    val source = getSkillSource(skill)
    val skillName = getSkillAnalyticsName(skill)
    val bundle =
      Bundle().apply {
        putString("source", source.sourceName)
        putString("skill_name", skillName)
        putString("skill_id", getSkillShortId(skill))
      }
    return bundle
  }

  private fun getSkillDestinationDir(originalImportDirName: String): File {
    return context.filesDir.resolve("skills/${normalizeSkillDirName(originalImportDirName)}")
  }

  /**
   * Turns a skill/folder name into a single safe path segment. Names come from the
   * user, a SKILL.md file, or a document provider's display name, so they may contain
   * path separators or ".." that would otherwise escape the skills directory (and a
   * later deleteRecursively() would then delete outside it).
   */
  private fun normalizeSkillDirName(name: String): String {
    // The normalized name is both the on-disk directory under skills/ and a
    // path segment of the local URL the skill's scripts/assets are loaded
    // from ("$LOCAL_URL_BASE/<dir>/scripts/..."), built by string
    // concatenation in getJsSkillUrl/getJsSkillWebviewUrl. A '?' or '#' in
    // the name turned the rest of that URL into a query/fragment, so the
    // script was never found and the skill silently never ran; a '%' made
    // an invalid percent-escape in the path. Map them to '-' like the path
    // separators.
    val normalized =
      name
        .replace("\\s+".toRegex(), "-")
        .replace('/', '-')
        .replace('\\', '-')
        .replace('?', '-')
        .replace('#', '-')
        .replace('%', '-')
        .trim('.')
    return normalized.ifEmpty { "skill" }
  }

  /** Resolves [relativePath] only if it stays strictly inside the app files dir. */
  private fun resolveInsideFilesDir(relativePath: String): File? {
    val base = context.filesDir.canonicalFile
    val target = File(base, relativePath).canonicalFile
    return if (target.path.startsWith(base.path + File.separator)) target else null
  }

  companion object {
    val DEFAULT_DISABLED_SKILLS =
      setOf("calculate-hash", "kitchen-adventure", "text-spinner", "send-email")

    /**
     * Converts the content of a skill.md file to a [Skill] proto.
     *
     * The expected format is:
     * ```
     * ---
     * name: name-of-the-skill
     * description: description of the skill
     * metadata:
     *   key: value
     * ---
     *
     * other instructions text
     * ```
     *
     * @return A [Pair] containing the parsed [Skill] proto (or null if errors occurred) and a list
     *   of error messages.
     */
    fun convertSkillMdToProto(
      mdContent: String,
      builtIn: Boolean,
      selected: Boolean,
      skillUrl: String = "",
      importDir: String = "",
    ): Pair<Skill?, List<String>> {
      val parts = mdContent.split("---")
      val errors = mutableListOf<String>()

      if (parts.size < 3) {
        errors.add("Invalid format: Expected at least two '---' sections.")
        return Pair(null, errors)
      }

      // Part 1: Header (index 1)
      val header = parts[1].trim()
      var name: String? = null
      var description: String? = null
      var requireSecret = false
      var requireSecretDescription = ""
      var homepage: String? = null

      var startMetadata = false
      for (line in header.lines()) {
        val trimmedLine = line.trim()
        if (trimmedLine == "metadata:") {
          startMetadata = true
          continue
        }
        if (!startMetadata) {
          when {
            trimmedLine.startsWith("name:") -> name = trimmedLine.substringAfter("name:").trim()
            trimmedLine.startsWith("description:") ->
              description = trimmedLine.substringAfter("description:").trim()
          }
        } else {
          when {
            trimmedLine.startsWith("require-secret:") ->
              requireSecret = trimmedLine.substringAfter("require-secret:").trim().toBoolean()
            trimmedLine.startsWith("require-secret-description:") ->
              requireSecretDescription =
                trimmedLine.substringAfter("require-secret-description:").trim()
            trimmedLine.startsWith("homepage:") ->
              homepage = trimmedLine.substringAfter("homepage:").trim()
          }
        }
      }

      if (name.isNullOrEmpty()) {
        errors.add("Missing or empty 'name' in the header.")
      }
      if (description.isNullOrEmpty()) {
        errors.add("Missing or empty 'description' in the header.")
      }

      // Part 2: Instructions (index 2 onwards)
      val instructions = parts.drop(2).joinToString("---").trim()

      if (errors.isNotEmpty()) {
        return Pair(null, errors)
      }

      val skill =
        Skill.newBuilder()
          .setName(name!!)
          .setDescription(description!!)
          .setInstructions(instructions)
          .setBuiltIn(builtIn)
          .setSelected(selected)
          .setSkillUrl(skillUrl)
          .setRequireSecret(requireSecret)
          .setRequireSecretDescription(requireSecretDescription)
          .setHomepage(homepage ?: "")
          .setImportDirName(importDir)
          .build()

      return Pair(skill, emptyList())
    }

    /**
     * Reads and parses SKILL.md files from assets/skills directories to load all built-in skills.
     *
     * @param context The application context.
     * @param builtInSelectionMap A map of skill names to their selection state and whether they
     *   were user-modified.
     * @return A list of [Skill] protos representing the built-in skills.
     */
    fun loadBuiltInSkills(
      context: Context,
      builtInSelectionMap: Map<String, Pair<Boolean /* selected */, Boolean /* userModified */>> =
        emptyMap(),
      defaultDisabledSkills: Set<String> = emptySet(),
    ): List<Skill> {
      val builtInSkills = mutableListOf<Skill>()
      try {
        val skillAssetDirs = context.assets.list("skills") ?: emptyArray()
        for (dirName in skillAssetDirs) {
          val skillMdPath = "skills/$dirName/SKILL.md"
          try {
            context.assets.open(skillMdPath).use { inputStream ->
              val mdContent = inputStream.bufferedReader().use { it.readText() }
              val (skillProto, errors) =
                convertSkillMdToProto(
                  mdContent,
                  builtIn = true,
                  // Selection state will be reconciled with DataStore later
                  selected = true,
                  importDir = "assets/skills/$dirName",
                )
              if (errors.isNotEmpty()) {
                Log.w(TAG, "Error parsing asset skill $dirName: ${errors.joinToString(", ")}")
              } else {
                skillProto?.let {
                  // Apply the previous selection state if the user explicitly modified it,
                  // otherwise use the default selection state.
                  val defaultSelected = it.name !in defaultDisabledSkills
                  val (persistedSelected, userModified) =
                    builtInSelectionMap[it.name] ?: Pair(defaultSelected, false)
                  val selectedState = if (userModified) persistedSelected else defaultSelected
                  builtInSkills.add(
                    it
                      .toBuilder()
                      .setSelected(selectedState)
                      .setUserModifiedSelection(userModified)
                      .build()
                  )
                  Log.d(TAG, "Added built-in skill: ${it.name}")
                }
              }
            }
          } catch (e: Exception) {
            Log.w(TAG, "SKILL.md not found or error reading for asset skill $dirName", e)
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error listing assets/skills", e)
      }
      return builtInSkills
    }
  }
}

fun getDisplayName(context: Context, uri: Uri): String {
  var name = ""
  try {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (nameIndex != -1 && cursor.moveToFirst()) {
        // A provider may return a null DISPLAY_NAME; assigning it to the
        // non-null name crashed below on name.ifEmpty, outside this try.
        name = cursor.getString(nameIndex) ?: ""
      }
    }
  } catch (e: Exception) {
    // Ignore
  }
  return name.ifEmpty { uri.path?.substringAfterLast('/') ?: "Unknown" }
}

// A skill's JS result is untrusted: an unbounded base64 string (or a small
// file declaring huge dimensions, e.g. 20000x20000) OOM-killed the app when
// decoded at full size. Cap the payload (~10 MB decoded) and downsample to
// at most 2048px on the long edge, which is plenty for a chat bubble.
private const val MAX_SKILL_IMAGE_BASE64_CHARS = 14_000_000
private const val MAX_SKILL_IMAGE_DIMENSION = 2048

/**
 * True only when [base64String] actually decodes to an image. The agent
 * tool layer used to count any non-blank base64 as "shown", but the chat
 * screen silently drops whatever [decodeBase64ToBitmap] cannot decode --
 * so a skill returning garbage base64 (or valid base64 of non-image bytes)
 * with a blank result text was reported to the model as a successful
 * image the user never saw. Probe the bounds here (no full decode) so the
 * caller can fail the empty result instead.
 */
fun isDecodableSkillImageBase64(base64String: String): Boolean {
  return try {
    val pureBase64 = base64String.substringAfter(",")
    if (pureBase64.length > MAX_SKILL_IMAGE_BASE64_CHARS) {
      false
    } else {
      val imageBytes = Base64.decode(pureBase64)
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
      bounds.outWidth > 0 && bounds.outHeight > 0
    }
  } catch (e: java.lang.Exception) {
    false
  }
}

fun decodeBase64ToBitmap(base64String: String): Bitmap? {
  return try {
    // 1. Clean the string (remove headers if present)
    val pureBase64 = base64String.substringAfter(",")
    if (pureBase64.length > MAX_SKILL_IMAGE_BASE64_CHARS) {
      Log.w(TAG, "Skill image base64 too large: ${pureBase64.length} chars")
      return null
    }

    // 2. Decode the Base64 string into a byte array
    val imageBytes = Base64.decode(pureBase64)

    // 3. Probe dimensions first, then decode downsampled.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      return null
    }
    var sampleSize = 1
    while (
      bounds.outWidth / sampleSize > MAX_SKILL_IMAGE_DIMENSION ||
        bounds.outHeight / sampleSize > MAX_SKILL_IMAGE_DIMENSION
    ) {
      sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, options)
  } catch (e: java.lang.Exception) {
    e.printStackTrace()
    null
  }
}


