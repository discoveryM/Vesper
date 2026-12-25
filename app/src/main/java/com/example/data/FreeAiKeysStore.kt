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
  val openRouterOrGroqKey: String = "",
  val safeBrowsingKey: String = "",
  val virusTotalKey: String = "",
  val cloudflareAccountId: String = "",
  val cloudflareApiToken: String = "",
) {
  val hasGeminiKey: Boolean get() = geminiKey.isNotBlank()
  val hasOpenRouterOrGroqKey: Boolean get() = openRouterOrGroqKey.isNotBlank()
  val hasSafeBrowsingKey: Boolean get() = safeBrowsingKey.isNotBlank()
  val hasVirusTotalKey: Boolean get() = virusTotalKey.isNotBlank()
  val hasCloudflareKey: Boolean
    get() = cloudflareAccountId.isNotBlank() && cloudflareApiToken.isNotBlank()
  val hasAnyAiProvider: Boolean
    get() = hasGeminiKey || hasOpenRouterOrGroqKey || hasCloudflareKey
  val hasAnyKey: Boolean
    get() =
      hasAnyAiProvider ||
        hasSafeBrowsingKey ||
        hasVirusTotalKey
  val configuredCount: Int
    get() =
      listOf(
        hasGeminiKey,
        hasOpenRouterOrGroqKey,
        hasCloudflareKey,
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
    openRouterOrGroqKey: String,
    safeBrowsingKey: String = _keysFlow.value.safeBrowsingKey,
    virusTotalKey: String = _keysFlow.value.virusTotalKey,
    cloudflareAccountId: String = _keysFlow.value.cloudflareAccountId,
    cloudflareApiToken: String = _keysFlow.value.cloudflareApiToken,
  ) {
    val cleanGemini = geminiKey.trim()
    val cleanOpenRouter = openRouterOrGroqKey.trim()
    val cleanSafeBrowsing = safeBrowsingKey.trim()
    val cleanVirusTotal = virusTotalKey.trim()
    val cleanCfAccountId = cloudflareAccountId.trim()
    val cleanCfApiToken = cloudflareApiToken.trim()
    prefs.edit()
      .putString(KEY_GEMINI, cleanGemini)
      .putString(KEY_OPENROUTER_GROQ, cleanOpenRouter)
      .putString(KEY_SAFE_BROWSING, cleanSafeBrowsing)
      .putString(KEY_VIRUS_TOTAL, cleanVirusTotal)
      .putString(KEY_CLOUDFLARE_ACCOUNT_ID, cleanCfAccountId)
      .putString(KEY_CLOUDFLARE_API_TOKEN, cleanCfApiToken)
      .apply()
    _keysFlow.value =
      FreeAiKeys(
        geminiKey = cleanGemini,
        openRouterOrGroqKey = cleanOpenRouter,
        safeBrowsingKey = cleanSafeBrowsing,
        virusTotalKey = cleanVirusTotal,
        cloudflareAccountId = cleanCfAccountId,
        cloudflareApiToken = cleanCfApiToken,
      )
  }

  fun saveVirusTotalKey(virusTotalKey: String) {
    val current = _keysFlow.value
    saveKeys(
      geminiKey = current.geminiKey,
      openRouterOrGroqKey = current.openRouterOrGroqKey,
      safeBrowsingKey = current.safeBrowsingKey,
      virusTotalKey = virusTotalKey,
      cloudflareAccountId = current.cloudflareAccountId,
      cloudflareApiToken = current.cloudflareApiToken,
    )
  }

  fun clearKeys() {
    prefs.edit().clear().apply()
    _keysFlow.value = FreeAiKeys()
  }

  private fun readKeys(): FreeAiKeys {
    val openRouterOrGroq =
      prefs.getString(KEY_OPENROUTER_GROQ, "").orEmpty().ifBlank {
        readBuildConfigSecret("GROQ_API_KEY").ifBlank {
          readBuildConfigSecret("OPENROUTER_API_KEY")
        }
      }
    val cfAccountId =
      prefs.getString(KEY_CLOUDFLARE_ACCOUNT_ID, "").orEmpty().ifBlank {
        readBuildConfigSecret("CLOUDFLARE_ACCOUNT_ID").ifBlank {
          readBuildConfigSecret("CLOUDFARE_ACCOUNTID")
        }
      }
    val cfApiToken =
      prefs.getString(KEY_CLOUDFLARE_API_TOKEN, "").orEmpty().ifBlank {
        readBuildConfigSecret("CLOUDFLARE_API_TOKEN").ifBlank {
          readBuildConfigSecret("CLOUDFLARE_API_KEY").ifBlank {
            readBuildConfigSecret("CLOUDFARE_API")
          }
        }
      }
    return FreeAiKeys(
      geminiKey =
        prefs.getString(KEY_GEMINI, "").orEmpty().ifBlank {
          readBuildConfigSecret("GEMINI_API_KEY")
        },
      openRouterOrGroqKey = openRouterOrGroq,
      safeBrowsingKey =
        prefs.getString(KEY_SAFE_BROWSING, "").orEmpty().ifBlank {
          readBuildConfigSecret("SAFE_BROWSING_API_KEY")
        },
      virusTotalKey =
        prefs.getString(KEY_VIRUS_TOTAL, "").orEmpty().ifBlank {
          readBuildConfigSecret("VIRUSTOTAL_API_KEY")
        },
      cloudflareAccountId = cfAccountId,
      cloudflareApiToken = cfApiToken,
    )
  }

  private fun readBuildConfigSecret(fieldName: String): String {
    val value =
      runCatching {
        val field = com.example.BuildConfig::class.java.getField(fieldName)
        (field.get(null) as? String)?.trim().orEmpty()
      }.getOrDefault("")
    if (
      value.startsWith("YOUR_", ignoreCase = true) ||
        value.endsWith("_DEFAULT_VALUE", ignoreCase = true)
    ) {
      return ""
    }
    return value
  }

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
    const val KEY_OPENROUTER_GROQ = "openrouter_or_groq_free_key"
    const val KEY_SAFE_BROWSING = "google_safe_browsing_api_key"
    const val KEY_VIRUS_TOTAL = "virustotal_api_key"
    const val KEY_CLOUDFLARE_ACCOUNT_ID = "cloudflare_account_id"
    const val KEY_CLOUDFLARE_API_TOKEN = "cloudflare_api_token"
  }
}
