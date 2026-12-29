package com.simorgh.data

import androidx.datastore.core.DataStore
import com.simorgh.proto.AccessTokenData
import com.simorgh.proto.BenchmarkResult
import com.simorgh.proto.BenchmarkResults
import com.simorgh.proto.Cutout
import com.simorgh.proto.CutoutCollection
import com.simorgh.proto.ImportedModel
import com.simorgh.proto.Settings
import com.simorgh.proto.Skill
import com.simorgh.proto.Skills
import com.simorgh.proto.Theme
import com.simorgh.proto.UserData
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

// TODO(b/423700720): Change to async (suspend) functions
interface DataStoreRepository {
  fun saveTextInputHistory(history: List<String>)

  fun readTextInputHistory(): List<String>

  fun saveTheme(theme: Theme)

  fun readTheme(): Theme

  fun saveAiChatNamingEnabled(enabled: Boolean)

  fun readAiChatNamingEnabled(): Boolean

  fun saveSecret(key: String, value: String)

  fun readSecret(key: String): String?

  fun deleteSecret(key: String)

  fun saveAccessTokenData(accessToken: String, refreshToken: String, expiresAt: Long)

  fun clearAccessTokenData()

  fun readAccessTokenData(): AccessTokenData?

  fun readImportedModels(): List<ImportedModel>

  /**
   * Atomically transforms the stored imported-model list. The transform runs
   * inside DataStore's updateData, which serializes writes, so it always
   * sees the newest list. The old read-modify-write pattern
   * (readImportedModels + saveImportedModels) raced across threads: deleting
   * a running imported model finishes on Dispatchers.Default while importing
   * another model or editing metadata happens on the main thread, and
   * whichever stale snapshot was written last resurrected the deleted model
   * or dropped the newly imported one from disk.
   */
  fun updateImportedModels(transform: (List<ImportedModel>) -> List<ImportedModel>)

  fun isTosAccepted(): Boolean

  fun acceptTos()

  fun isGemmaTermsOfUseAccepted(): Boolean

  fun acceptGemmaTermsOfUse()

  fun addCutout(cutout: Cutout)

  fun getAllCutouts(): List<Cutout>

  fun setCutout(newCutout: Cutout)

  fun setCutouts(cutouts: List<Cutout>)

  fun setHasSeenBenchmarkComparisonHelp(seen: Boolean)

  fun getHasSeenBenchmarkComparisonHelp(): Boolean

  fun addBenchmarkResult(result: BenchmarkResult)

  fun getAllBenchmarkResults(): List<BenchmarkResult>

  fun deleteBenchmarkResult(result: BenchmarkResult)

  fun addSkill(skill: Skill)

  fun setSkills(skills: List<Skill>)

  /**
   * Atomically transforms the stored skill list inside DataStore's
   * updateData, which serializes writes, so the transform always sees the
   * newest list. Editing a skill used to read the whole list, map it, and
   * write it back with setSkills: a delete/toggle/add landing between the
   * read and the write (all launched on Dispatchers.IO) was silently
   * reverted on disk -- a deleted skill resurrected with its files already
   * gone, a fresh toggle flipped back, or a newly added skill dropped.
   */
  fun updateSkills(transform: (List<Skill>) -> List<Skill>)

  fun setSkillSelected(skill: Skill, selected: Boolean)

  fun setAllSkillsSelected(selected: Boolean)

  fun getAllSkills(): List<Skill>

  fun deleteSkill(name: String)

  suspend fun deleteSkills(names: Set<String>)

  /** Records that a promo with the specified ID has been viewed. */
  fun addViewedPromoId(promoId: String)

  /** Removes a viewed promo record. */
  fun removeViewedPromoId(promoId: String)

  /** Returns whether a promo with the specified ID has been viewed. */
  fun hasViewedPromo(promoId: String): Boolean

  fun isOnboardingCompleted(): Boolean

  fun setOnboardingCompleted(completed: Boolean)

  fun getUserOnboardingChoices(): List<String>

  fun setUserOnboardingChoices(choices: List<String>)

  fun getRecommendedModelName(): String?

  fun setRecommendedModelName(name: String?)
}

/** Repository for managing data using Proto DataStore. */
class DefaultDataStoreRepository(
  private val dataStore: DataStore<Settings>,
  private val userDataDataStore: DataStore<UserData>,
  private val cutoutDataStore: DataStore<CutoutCollection>,
  private val benchmarkResultsDataStore: DataStore<BenchmarkResults>,
  private val skillsDataStore: DataStore<Skills>,
) : DataStoreRepository {
  override fun saveTextInputHistory(history: List<String>) {
    // The history sheet keys its LazyColumn rows by the text itself, so a
    // duplicated entry (e.g. restored from an older backup) crashes it with
    // a duplicate-key error. Keep the stored list unique, most recent first.
    val uniqueHistory = history.distinct()
    runBlocking {
      dataStore.updateData { settings ->
        settings.toBuilder().clearTextInputHistory().addAllTextInputHistory(uniqueHistory).build()
      }
    }
  }

  override fun readTextInputHistory(): List<String> {
    return runBlocking {
      val settings = dataStore.data.first()
      // Heal duplicates already stored by older versions/backups on read;
      // the next save persists the cleaned list.
      settings.textInputHistoryList.distinct()
    }
  }

  override fun saveTheme(theme: Theme) {
    runBlocking {
      dataStore.updateData { settings -> settings.toBuilder().setTheme(theme).build() }
    }
  }

  override fun readTheme(): Theme {
    return runBlocking {
      val settings = dataStore.data.first()
      val curTheme = settings.theme
      // Use "auto" as the default theme.
      if (curTheme == Theme.THEME_UNSPECIFIED) Theme.THEME_AUTO else curTheme
    }
  }

  override fun saveAiChatNamingEnabled(enabled: Boolean) {
    runBlocking {
      dataStore.updateData { settings ->
        settings.toBuilder().setIsAiChatNamingDisabled(!enabled).build()
      }
    }
  }

  override fun readAiChatNamingEnabled(): Boolean {
    return runBlocking { !dataStore.data.first().isAiChatNamingDisabled }
  }

  override fun saveSecret(key: String, value: String) {
    runBlocking {
      userDataDataStore.updateData { userData ->
        userData.toBuilder().putSecrets(key, value).build()
      }
    }
  }

  override fun readSecret(key: String): String? {
    return runBlocking { userDataDataStore.data.first().secretsMap[key] }
  }

  override fun deleteSecret(key: String) {
    runBlocking {
      userDataDataStore.updateData { userData -> userData.toBuilder().removeSecrets(key).build() }
    }
  }

  override fun saveAccessTokenData(accessToken: String, refreshToken: String, expiresAt: Long) {
    runBlocking {
      // Clear the entry in old data store.
      dataStore.updateData { settings -> settings.toBuilder().clearAccessTokenData().build() }

      userDataDataStore.updateData { userData ->
        userData
          .toBuilder()
          .setAccessTokenData(
            AccessTokenData.newBuilder()
              .setAccessToken(accessToken)
              .setRefreshToken(refreshToken)
              .setExpiresAtMs(expiresAt)
              .build()
          )
          .build()
      }
    }
  }

  override fun clearAccessTokenData() {
    runBlocking {
      dataStore.updateData { settings -> settings.toBuilder().clearAccessTokenData().build() }
      userDataDataStore.updateData { userData ->
        userData.toBuilder().clearAccessTokenData().build()
      }
    }
  }

  override fun readAccessTokenData(): AccessTokenData? {
    return runBlocking {
      val userData = userDataDataStore.data.first()
      // Older versions stored the Hugging Face tokens in Settings
      // (settings.pb), and only saveAccessTokenData()/clearAccessTokenData()
      // ever cleared that copy. An upgraded install that never logs in
      // again therefore kept a live refresh token in settings.pb forever --
      // and unlike user_data.pb, settings.pb is not excluded from cloud
      // backup / device transfer, so the plain-text token left the device
      // with every backup. Migrate it into user_data.pb (preserving the
      // login) when no newer token is stored there, then always purge the
      // legacy copy on read.
      val settings = dataStore.data.first()
      if (settings.hasAccessTokenData()) {
        val legacy = settings.accessTokenData
        val hasLegacyToken = legacy.accessToken.isNotEmpty() || legacy.refreshToken.isNotEmpty()
        val current = userData.accessTokenData
        val hasCurrentToken = current.accessToken.isNotEmpty() || current.refreshToken.isNotEmpty()
        var result = current
        if (hasLegacyToken && !hasCurrentToken) {
          userDataDataStore.updateData { data ->
            data.toBuilder().setAccessTokenData(legacy).build()
          }
          result = legacy
        }
        dataStore.updateData { data -> data.toBuilder().clearAccessTokenData().build() }
        result
      } else {
        userData.accessTokenData
      }
    }
  }

  override fun updateImportedModels(transform: (List<ImportedModel>) -> List<ImportedModel>) {
    runBlocking {
      dataStore.updateData { settings ->
        val updated = transform(settings.importedModelList)
        settings.toBuilder().clearImportedModel().addAllImportedModel(updated).build()
      }
    }
  }

  override fun readImportedModels(): List<ImportedModel> {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.importedModelList
    }
  }

  override fun isTosAccepted(): Boolean {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.isTosAccepted
    }
  }

  override fun acceptTos() {
    runBlocking {
      dataStore.updateData { settings -> settings.toBuilder().setIsTosAccepted(true).build() }
    }
  }

  override fun isGemmaTermsOfUseAccepted(): Boolean {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.isGemmaTermsAccepted
    }
  }

  override fun acceptGemmaTermsOfUse() {
    runBlocking {
      dataStore.updateData { settings ->
        settings.toBuilder().setIsGemmaTermsAccepted(true).build()
      }
    }
  }

  override fun addCutout(cutout: Cutout) {
    runBlocking {
      cutoutDataStore.updateData { cutouts -> cutouts.toBuilder().addCutout(cutout).build() }
    }
  }

  override fun getAllCutouts(): List<Cutout> {
    return runBlocking { cutoutDataStore.data.first().cutoutList }
  }

  override fun setCutout(newCutout: Cutout) {
    runBlocking {
      cutoutDataStore.updateData { cutouts ->
        var index = -1
        for (i in 0..<cutouts.cutoutCount) {
          val cutout = cutouts.cutoutList.get(i)
          if (cutout.id == newCutout.id) {
            index = i
            break
          }
        }
        if (index >= 0) {
          cutouts.toBuilder().setCutout(index, newCutout).build()
        } else {
          cutouts
        }
      }
    }
  }

  override fun setCutouts(cutouts: List<Cutout>) {
    runBlocking {
      cutoutDataStore.updateData { CutoutCollection.newBuilder().addAllCutout(cutouts).build() }
    }
  }

  override fun setHasSeenBenchmarkComparisonHelp(seen: Boolean) {
    runBlocking {
      dataStore.updateData { settings ->
        settings.toBuilder().setHasSeenBenchmarkComparisonHelp(seen).build()
      }
    }
  }

  override fun getHasSeenBenchmarkComparisonHelp(): Boolean {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.hasSeenBenchmarkComparisonHelp
    }
  }

  override fun addBenchmarkResult(result: BenchmarkResult) {
    runBlocking {
      benchmarkResultsDataStore.updateData { results ->
        results.toBuilder().addResult(0, result).build()
      }
    }
  }

  override fun getAllBenchmarkResults(): List<BenchmarkResult> {
    return runBlocking { benchmarkResultsDataStore.data.first().resultList }
  }

  override fun deleteBenchmarkResult(result: BenchmarkResult) {
    runBlocking {
      benchmarkResultsDataStore.updateData { results ->
        // Delete by value, not by UI index: a benchmark finishing and
        // prepending its result between the UI reading an index and this
        // delete shifted every stored entry, so the index removed a
        // different result than the one the user chose. Identical duplicate
        // results are indistinguishable, so removing the first equal entry
        // is exact; an absent result is a no-op.
        val index = results.resultList.indexOfFirst { it == result }
        if (index >= 0) {
          results.toBuilder().removeResult(index).build()
        } else {
          results
        }
      }
    }
  }

  override fun addSkill(skill: Skill) {
    runBlocking {
      skillsDataStore.updateData { skills ->
        val newSkills = buildList {
          add(skill)
          addAll(skills.skillList)
        }
        skills.toBuilder().clearSkill().addAllSkill(newSkills).build()
      }
    }
  }

  override fun setSkills(skills: List<Skill>) {
    runBlocking {
      skillsDataStore.updateData { curSkills ->
        curSkills.toBuilder().clearSkill().addAllSkill(skills).build()
      }
    }
  }

  override fun updateSkills(transform: (List<Skill>) -> List<Skill>) {
    runBlocking {
      skillsDataStore.updateData { skills ->
        val updated = transform(skills.skillList)
        skills.toBuilder().clearSkill().addAllSkill(updated).build()
      }
    }
  }

  override fun setSkillSelected(skill: Skill, selected: Boolean) {
    runBlocking {
      skillsDataStore.updateData { skills ->
        val newSkills =
          skills.skillList.map { curSkill ->
            if (curSkill.name == skill.name) {
              curSkill.toBuilder().setSelected(selected).setUserModifiedSelection(true).build()
            } else {
              curSkill
            }
          }
        Skills.newBuilder().addAllSkill(newSkills).build()
      }
    }
  }

  override fun setAllSkillsSelected(selected: Boolean) {
    runBlocking {
      skillsDataStore.updateData { skills ->
        val newSkills =
          skills.skillList.map { curSkill ->
            curSkill.toBuilder().setSelected(selected).setUserModifiedSelection(true).build()
          }
        Skills.newBuilder().addAllSkill(newSkills).build()
      }
    }
  }

  override fun getAllSkills(): List<Skill> {
    return runBlocking { skillsDataStore.data.first().skillList }
  }

  override fun deleteSkill(name: String) {
    runBlocking {
      skillsDataStore.updateData { skills ->
        val newSkills = skills.skillList.filter { it.name != name }
        Skills.newBuilder().addAllSkill(newSkills).build()
      }
    }
  }

  override suspend fun deleteSkills(names: Set<String>) {
    skillsDataStore.updateData { skills ->
      val newSkills = skills.skillList.filter { it.name !in names }
      skills.toBuilder().clearSkill().addAllSkill(newSkills).build()
    }
  }

  override fun addViewedPromoId(promoId: String) {
    runBlocking {
      dataStore.updateData { settings ->
        if (settings.viewedPromoIdList.contains(promoId)) {
          settings
        } else {
          settings.toBuilder().addViewedPromoId(promoId).build()
        }
      }
    }
  }

  override fun removeViewedPromoId(promoId: String) {
    runBlocking {
      dataStore.updateData { settings ->
        val newList = settings.viewedPromoIdList.filter { it != promoId }
        settings.toBuilder().clearViewedPromoId().addAllViewedPromoId(newList).build()
      }
    }
  }

  override fun hasViewedPromo(promoId: String): Boolean {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.viewedPromoIdList.contains(promoId)
    }
  }

  override fun isOnboardingCompleted(): Boolean {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.isOnboardingCompleted
    }
  }

  override fun setOnboardingCompleted(completed: Boolean) {
    runBlocking {
      dataStore.updateData { settings ->
        settings.toBuilder().setIsOnboardingCompleted(completed).build()
      }
    }
  }

  override fun getUserOnboardingChoices(): List<String> {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.onboardingChoicesList
    }
  }

  override fun setUserOnboardingChoices(choices: List<String>) {
    runBlocking {
      dataStore.updateData { settings ->
        settings.toBuilder().clearOnboardingChoices().addAllOnboardingChoices(choices).build()
      }
    }
  }

  override fun getRecommendedModelName(): String? {
    return runBlocking {
      val settings = dataStore.data.first()
      settings.recommendedModelName.ifEmpty { null }
    }
  }

  override fun setRecommendedModelName(name: String?) {
    runBlocking {
      dataStore.updateData { settings ->
        settings.toBuilder().setRecommendedModelName(name ?: "").build()
      }
    }
  }
}

