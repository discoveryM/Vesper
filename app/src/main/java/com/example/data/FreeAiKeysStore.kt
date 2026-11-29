package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class FreeAiKeys(
  val geminiKey: String = "",
  val perplexityKey: String = "",
  val openRouterOrGroqKey: String = "",
  val safeBrowsingKey: String = "",
  val virusTotalKey: String = "",
) {
  val hasGeminiKey: Boolean get() = geminiKey.isNotBlank()
  val hasPerplexityKey: Boolean get() = perplexityKey.isNotBlank()
  val hasOpenRouterOrGroqKey: Boolean get() = openRouterOrGroqKey.isNotBlank()
  val hasSafeBrowsingKey: Boolean get() = safeBrowsingKey.isNotBlank()
  val hasVirusTotalKey: Boolean get() = virusTotalKey.isNotBlank()
  val hasAnyKey: Boolean
    get() =
      hasGeminiKey ||
        hasPerplexityKey ||
        hasOpenRouterOrGroqKey ||
        hasSafeBrowsingKey ||
        hasVirusTotalKey
  val configuredCount: Int
    get() =
      listOf(
        hasGeminiKey,
        hasPerplexityKey,
        hasOpenRouterOrGroqKey,
        hasSafeBrowsingKey,
        hasVirusTotalKey,
      ).count { it }
  val isGroqKey: Boolean get() = openRouterOrGroqKey.trim().startsWith("gsk_", ignoreCase = true)
}

/**
 * Stores optional user-entered AI & Security API keys exclusively on-device using hardware-backed
 * EncryptedSharedPreferences (AES256_GCM). Never logs or transmits keys outside direct API calls.
 */
class FreeAiKeysStore(context: Context) {

  private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)
  private val _keysFlow = MutableStateFlow(readKeys())
  val keysFlow: StateFlow<FreeAiKeys> = _keysFlow.asStateFlow()

  fun getKeys(): FreeAiKeys = _keysFlow.value

  fun saveKeys(
    geminiKey: String,
    perplexityKey: String,
    openRouterOrGroqKey: String,
    safeBrowsingKey: String = _keysFlow.value.safeBrowsingKey,
    virusTotalKey: String = _keysFlow.value.virusTotalKey,
  ) {
    val cleanGemini = geminiKey.trim()
    val cleanPerplexity = perplexityKey.trim()
    val cleanOpenRouter = openRouterOrGroqKey.trim()
    val cleanSafeBrowsing = safeBrowsingKey.trim()
    val cleanVirusTotal = virusTotalKey.trim()
    prefs.edit()
      .putString(KEY_GEMINI, cleanGemini)
      .putString(KEY_PERPLEXITY, cleanPerplexity)
      .putString(KEY_OPENROUTER_GROQ, cleanOpenRouter)
      .putString(KEY_SAFE_BROWSING, cleanSafeBrowsing)
      .putString(KEY_VIRUS_TOTAL, cleanVirusTotal)
      .apply()
    _keysFlow.value =
      FreeAiKeys(
        geminiKey = cleanGemini,
        perplexityKey = cleanPerplexity,
        openRouterOrGroqKey = cleanOpenRouter,
        safeBrowsingKey = cleanSafeBrowsing,
        virusTotalKey = cleanVirusTotal,
      )
  }

  fun saveVirusTotalKey(virusTotalKey: String) {
    val current = _keysFlow.value
    saveKeys(
      geminiKey = current.geminiKey,
      perplexityKey = current.perplexityKey,
      openRouterOrGroqKey = current.openRouterOrGroqKey,
      safeBrowsingKey = current.safeBrowsingKey,
      virusTotalKey = virusTotalKey,
    )
  }

  fun clearKeys() {
    prefs.edit().clear().apply()
    _keysFlow.value = FreeAiKeys()
  }

  private fun readKeys(): FreeAiKeys =
    FreeAiKeys(
      geminiKey = prefs.getString(KEY_GEMINI, "").orEmpty(),
      perplexityKey = prefs.getString(KEY_PERPLEXITY, "").orEmpty(),
      openRouterOrGroqKey = prefs.getString(KEY_OPENROUTER_GROQ, "").orEmpty(),
      safeBrowsingKey = prefs.getString(KEY_SAFE_BROWSING, "").orEmpty(),
      virusTotalKey = prefs.getString(KEY_VIRUS_TOTAL, "").orEmpty(),
    )

  private fun createEncryptedPrefs(appContext: Context): SharedPreferences {
    val masterKey =
      MasterKey.Builder(appContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    return EncryptedSharedPreferences.create(
      appContext,
      PREFS_FILE_NAME,
      masterKey,
      EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
      EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
  }

  private companion object {
    const val PREFS_FILE_NAME = "vesper_encrypted_free_ai_keys"
    const val KEY_GEMINI = "gemini_free_api_key"
    const val KEY_PERPLEXITY = "perplexity_api_key"
    const val KEY_OPENROUTER_GROQ = "openrouter_or_groq_free_key"
    const val KEY_SAFE_BROWSING = "google_safe_browsing_api_key"
    const val KEY_VIRUS_TOTAL = "virustotal_api_key"
  }
}
