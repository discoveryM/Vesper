package com.example.data

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import com.example.ai.CallerIdResearchEngine
import com.example.security.SecurityShieldEngine

enum class ClipboardActionType(
  val pillLabel: String,
) {
  PHONE_NUMBER(pillLabel = "Scan Caller ID & Spam"),
  URL_LINK(pillLabel = "Check Link Safety"),
  LONG_TEXT(pillLabel = "Summarize Copied Text"),
  FOREIGN_TEXT(pillLabel = "Translate Text"),
}

@Immutable
data class SmartClipboardSuggestion(
  val type: ClipboardActionType,
  val rawText: String,
  val commandToRun: String,
)

/**
 * Privacy-respecting Smart Clipboard classifier & user-consent preference store.
 * Never reads or forwards clipboard text unless the user explicitly enables Smart Clipboard Access.
 */
object SmartClipboardClassifier {

  private const val PREFS_NAME = "vesper_clipboard_prefs"
  private const val KEY_PERMISSION_GRANTED = "smart_clipboard_consent_granted"
  private const val KEY_PROMPT_DISMISSED = "smart_clipboard_consent_dismissed"

  private val NON_ASCII_FOREIGN_SCRIPT_REGEX =
    Regex("[\\u0900-\\u09FF\\u0600-\\u06FF\\u0400-\\u04FF\\u3040-\\u30FF\\u4E00-\\u9FFF\\uAC00-\\uD7AF]")
  private val EUROPEAN_DIACRITIC_REGEX = Regex("[¿¡ñçáéíóúüàèìòùâêîôûäöüß]{2,}|[¿¡ñ]", RegexOption.IGNORE_CASE)
  private val COMMON_SPANISH_FRENCH_WORDS_REGEX =
    Regex("\\b(hola|gracias|por favor|donde|como estas|bonjour|merci|sil vous plait)\\b", RegexOption.IGNORE_CASE)

  fun hasUserConsent(context: Context): Boolean {
    return context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_PERMISSION_GRANTED, false)
  }

  fun isConsentPromptDismissed(context: Context): Boolean {
    return context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_PROMPT_DISMISSED, false)
  }

  fun setUserConsent(context: Context, granted: Boolean) {
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit {
        putBoolean(KEY_PERMISSION_GRANTED, granted)
        if (granted) putBoolean(KEY_PROMPT_DISMISSED, false)
      }
  }

  fun dismissConsentPrompt(context: Context) {
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit { putBoolean(KEY_PROMPT_DISMISSED, true) }
  }

  fun readAndClassifyClipboard(context: Context): SmartClipboardSuggestion? {
    if (!hasUserConsent(context)) return null
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    if (!cm.hasPrimaryClip()) return null
    val item = cm.primaryClip?.getItemAt(0) ?: return null
    val text = item.coerceToText(context)?.toString()?.trim().orEmpty()
    return classifyText(text)
  }

  fun classifyText(rawText: String): SmartClipboardSuggestion? {
    val clean = rawText.trim()
    if (clean.length < 4) return null

    // 1. Phone number -> "Scan Caller ID & Spam"
    val phone = CallerIdResearchEngine.extractPhoneNumber(clean)
    if (phone != null && clean.length <= 42) {
      return SmartClipboardSuggestion(
        type = ClipboardActionType.PHONE_NUMBER,
        rawText = clean,
        commandToRun = phone,
      )
    }

    // 2. URL/Link -> "Check Link Safety"
    val url = SecurityShieldEngine.extractFirstUrl(clean)
    if (url != null && clean.length <= 240) {
      return SmartClipboardSuggestion(
        type = ClipboardActionType.URL_LINK,
        rawText = clean,
        commandToRun = "Check if this link is safe: $url",
      )
    }

    // 3. Long text (>150 chars) -> "Summarize Copied Text"
    if (clean.length > 150) {
      return SmartClipboardSuggestion(
        type = ClipboardActionType.LONG_TEXT,
        rawText = clean,
        commandToRun = "Summarize the following text concisely:\n\n${clean.take(2800)}",
      )
    }

    // 4. Foreign text -> "Translate Text"
    if (looksLikeForeignText(clean)) {
      return SmartClipboardSuggestion(
        type = ClipboardActionType.FOREIGN_TEXT,
        rawText = clean,
        commandToRun = "Translate this text accurately into natural English (and explain any idioms):\n\n$clean",
      )
    }

    return null
  }

  fun looksLikeForeignText(text: String): Boolean {
    return NON_ASCII_FOREIGN_SCRIPT_REGEX.containsMatchIn(text) ||
      EUROPEAN_DIACRITIC_REGEX.containsMatchIn(text) ||
      COMMON_SPANISH_FRENCH_WORDS_REGEX.containsMatchIn(text)
  }
}
