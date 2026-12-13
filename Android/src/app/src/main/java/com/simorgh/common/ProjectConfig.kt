package com.simorgh.common

import androidx.core.net.toUri
import net.openid.appauth.AuthorizationServiceConfiguration

object ProjectConfig {
  // Hugging Face Client ID.
  //
  const val clientId = "d5db4e83-beae-4d8a-88bc-cf74ed572f40"

  // Registered redirect URI.
  //
  // The scheme needs to match the
  // "android.defaultConfig.manifestPlaceholders["appAuthRedirectScheme"]" field in
  // "build.gradle.kts".
  const val redirectUri = "org.persia.simorgh.lab://oauth"

  // OAuth 2.0 Endpoints (Authorization + Token Exchange)
  private const val authEndpoint = "https://huggingface.co/oauth/authorize"
  private const val tokenEndpoint = "https://huggingface.co/oauth/token"

  // OAuth service configuration (AppAuth library requires this)
  val authServiceConfig =
    AuthorizationServiceConfiguration(
      authEndpoint.toUri(), // Authorization endpoint
      tokenEndpoint.toUri(), // Token exchange endpoint
    )
}

