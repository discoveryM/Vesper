package com.example.plugins

import android.net.Uri
import net.openid.appauth.AuthorizationServiceConfiguration

/**
 * Runtime OAuth settings for a public native-app client.
 *
 * Register each provider in its official developer console. Use Authorization
 * Code + PKCE, exact redirect URI matching, and only the scopes required by the
 * selected actions. Client IDs are identifiers, not passwords; client secrets
 * must never be embedded in this Android app.
 */
data class OAuthProviderConfig(
  val providerId: String,
  val clientId: String,
  val authorizationEndpoint: String,
  val tokenEndpoint: String,
  val redirectUri: String,
  val scopes: Set<String>,
) {
  fun toServiceConfiguration() = AuthorizationServiceConfiguration(
    Uri.parse(authorizationEndpoint),
    Uri.parse(tokenEndpoint),
  )

  fun isConfigured(): Boolean =
    providerId.isNotBlank() &&
      clientId.isNotBlank() &&
      authorizationEndpoint.startsWith("https://") &&
      tokenEndpoint.startsWith("https://") &&
      redirectUri.isNotBlank() &&
      scopes.isNotEmpty()
}
