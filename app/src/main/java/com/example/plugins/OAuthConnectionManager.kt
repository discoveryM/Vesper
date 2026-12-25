package com.example.plugins

import android.content.Context
import android.content.Intent
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.CodeVerifierUtil
import net.openid.appauth.ResponseTypeValues

/**
 * AppAuth-based Authorization Code + PKCE helper for native public clients.
 * The serialized AuthState (including refresh token) is encrypted at rest.
 *
 * Production deployments should additionally consider a backend token broker
 * for provider APIs that require confidential clients or centralized controls.
 */
class OAuthConnectionManager(context: Context) {
  private val appContext = context.applicationContext
  private val preferences by lazy {
    val masterKey = MasterKey.Builder(appContext)
      .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
      .build()
    EncryptedSharedPreferences.create(
      appContext,
      "vesper_oauth_states",
      masterKey,
      EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
      EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
  }

  fun createAuthorizationIntent(
    service: AuthorizationService,
    config: OAuthProviderConfig,
  ): Intent {
    require(config.isConfigured()) { "OAuth provider configuration is incomplete." }
    val verifier = CodeVerifierUtil.generateRandomCodeVerifier()
    val challenge = CodeVerifierUtil.deriveCodeVerifierChallenge(verifier)
    val request = AuthorizationRequest.Builder(
      config.toServiceConfiguration(),
      config.clientId,
      ResponseTypeValues.CODE,
      android.net.Uri.parse(config.redirectUri),
    )
      .setScope(config.scopes.joinToString(" "))
      .setCodeVerifier(verifier, challenge, AuthorizationRequest.CODE_CHALLENGE_METHOD_S256)
      .build()

    preferences.edit()
      .putString("pending_verifier_${config.providerId}", verifier)
      .apply()

    return service.getAuthorizationRequestIntent(request)
  }

  fun exchangeAuthorizationResponse(
    service: AuthorizationService,
    config: OAuthProviderConfig,
    response: AuthorizationResponse,
    onComplete: (Boolean, String?) -> Unit,
  ) {
    val verifier = preferences.getString("pending_verifier_${config.providerId}", null)
    if (verifier.isNullOrBlank()) {
      onComplete(false, "The sign-in session expired. Please connect again.")
      return
    }

    val tokenRequest = response.createTokenExchangeRequest().newBuilder()
      .setCodeVerifier(verifier)
      .build()
    val authState = AuthState(config.toServiceConfiguration())
    authState.update(response, null)

    service.performTokenRequest(tokenRequest) { tokenResponse, exception ->
      preferences.edit().remove("pending_verifier_${config.providerId}").apply()
      authState.update(tokenResponse, exception)
      if (exception != null || tokenResponse?.accessToken.isNullOrBlank()) {
        onComplete(false, "Account authorization failed. Please try again.")
        return@performTokenRequest
      }
      preferences.edit()
        .putString("auth_state_${config.providerId}", authState.jsonSerializeString())
        .apply()
      onComplete(true, null)
    }
  }

  fun withFreshAccessToken(
    service: AuthorizationService,
    providerId: String,
    onToken: (String?, String?) -> Unit,
  ) {
    val serialized = preferences.getString("auth_state_$providerId", null)
    if (serialized.isNullOrBlank()) {
      onToken(null, "Connect this account first.")
      return
    }

    val state = runCatching { AuthState.jsonDeserialize(serialized) }.getOrElse {
      onToken(null, "Saved authorization is invalid. Please reconnect.")
      return
    }

    state.performActionWithFreshTokens(service) { accessToken, _, exception ->
      preferences.edit()
        .putString("auth_state_$providerId", state.jsonSerializeString())
        .apply()
      if (exception != null || accessToken.isNullOrBlank()) {
        onToken(null, "Could not refresh authorization. Please reconnect.")
      } else {
        onToken(accessToken, null)
      }
    }
  }

  fun isConnected(providerId: String): Boolean =
    !preferences.getString("auth_state_$providerId", null).isNullOrBlank()

  fun disconnect(providerId: String) {
    preferences.edit()
      .remove("auth_state_$providerId")
      .remove("pending_verifier_$providerId")
      .apply()
  }

  companion object {
    fun responseFromIntent(intent: Intent?): AuthorizationResponse? =
      intent?.let(AuthorizationResponse::fromIntent)
  }
}
