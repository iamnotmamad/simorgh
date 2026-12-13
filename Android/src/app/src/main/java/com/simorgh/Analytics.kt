package com.simorgh

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics

private var hasLoggedAnalyticsWarning = false

val firebaseAnalytics: FirebaseAnalytics?
  get() =
    runCatching { Firebase.analytics }
      .onFailure { exception ->
        // Firebase.analytics can throw an exception if goolgle-services is not set up, e.g.,
        // missing google-services.json.
        if (!hasLoggedAnalyticsWarning) {
          Log.w("AGAnalyticsFirebase", "Firebase Analytics is not available", exception)
        }
      }
      .getOrNull()

enum class SimorghEvent(val id: String) {
  CAPABILITY_SELECT(id = "capability_select"),
  MODEL_DOWNLOAD(id = "model_download"),
  GENERATE_ACTION(id = "generate_action"),
  BUTTON_CLICKED(id = "button_clicked"),
  SKILL_MANAGEMENT(id = "skill_management"),
  SKILL_EXECUTION(id = "skill_execution"),
  CHAT_HISTORY(id = "chat_history"),
  MCP_MANAGEMENT(id = "mcp_management"),
  MCP_EXECUTION(id = "mcp_execution"),
}


