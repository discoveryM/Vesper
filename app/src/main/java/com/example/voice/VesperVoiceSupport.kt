package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.edit
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceLanguageOption(
  val displayLabel: String,
  val bcp47Tag: String?,
) {
  AUTO_DETECT(displayLabel = "Auto-Detect", bcp47Tag = null),
  HINDI(displayLabel = "Hindi (hi-IN)", bcp47Tag = "hi-IN"),
  ENGLISH_IN(displayLabel = "English (en-IN)", bcp47Tag = "en-IN"),
  ASSAMESE(displayLabel = "Assamese (as-IN)", bcp47Tag = "as-IN"),
  BENGALI(displayLabel = "Bengali (bn-IN)", bcp47Tag = "bn-IN"),
  SPANISH(displayLabel = "Spanish (es-ES)", bcp47Tag = "es-ES"),
  ;

  companion object {
    fun fromNameOrTag(raw: String?): VoiceLanguageOption {
      if (raw.isNullOrBlank()) return AUTO_DETECT
      return entries.firstOrNull {
        it.name.equals(raw, ignoreCase = true) ||
          it.bcp47Tag?.equals(raw, ignoreCase = true) == true
      } ?: AUTO_DETECT
    }
  }
}

/**
 * Shared process-wide store for the active Voice Mode language selection so both
 * AssistantOverlayActivity and MainActivity/HomeScreen stay synchronized immediately.
 */
object VoiceLanguageStore {
  private const val PREFS_NAME = "vesper_voice_prefs"
  private const val KEY_SELECTED_LANG = "selected_voice_language"

  private val _selectedLanguageFlow = MutableStateFlow<VoiceLanguageOption?>(null)

  fun flow(context: Context): StateFlow<VoiceLanguageOption> {
    if (_selectedLanguageFlow.value == null) {
      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      _selectedLanguageFlow.value =
        VoiceLanguageOption.fromNameOrTag(prefs.getString(KEY_SELECTED_LANG, null))
    }
    @Suppress("UNCHECKED_CAST")
    return _selectedLanguageFlow as StateFlow<VoiceLanguageOption>
  }

  fun getSelected(context: Context): VoiceLanguageOption {
    val current = _selectedLanguageFlow.value
    if (current != null) return current
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val loaded = VoiceLanguageOption.fromNameOrTag(prefs.getString(KEY_SELECTED_LANG, null))
    _selectedLanguageFlow.value = loaded
    return loaded
  }

  fun setSelected(context: Context, option: VoiceLanguageOption) {
    _selectedLanguageFlow.value = option
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_SELECTED_LANG, option.name)
    }
  }
}

object VesperVoiceLanguageDetector {
  private val DEVANAGARI_REGEX = Regex("[\\u0900-\\u097F]")
  private val BENGALI_ASSAMESE_REGEX = Regex("[\\u0980-\\u09FF]")
  private val ASSAMESE_UNIQUE_REGEX = Regex("[\\u09F0\\u09F1]")
  private val SPANISH_DIACRITICS_REGEX = Regex("[¿¡ñáéíóúüÑÁÉÍÓÚÜ]")
  private val HINGLISH_WORDS_REGEX =
    Regex(
      "\\b(namaste|kaise|kya|kyon|kyu|nahi|nahin|haan|han|aap|mera|meri|mere|tum|bhai|yaar|theek|acha|accha|batao|samjhao|karo|kijiye|shukriya|dhanyavaad)\\b",
      RegexOption.IGNORE_CASE,
    )

  /**
   * Configures SpeechRecognizer intent dynamically for the selected language.
   */
  fun applyRecognizerLanguage(
    intent: Intent,
    selectedOption: VoiceLanguageOption,
    fallbackLocaleTag: String = Locale.getDefault().toLanguageTag().ifBlank { "en-IN" },
  ) {
    val langTag = selectedOption.bcp47Tag ?: fallbackLocaleTag
    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
    if (selectedOption != VoiceLanguageOption.AUTO_DETECT) {
      intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, langTag)
    }
  }

  /**
   * Detects the natural BCP-47 TTS locale from the response text (Devanagari/Hindi,
   * Assamese/Bengali script, Spanish cues, or fallback to selected voice language).
   */
  fun detectTtsLanguageTag(
    text: String,
    selectedOption: VoiceLanguageOption,
  ): String {
    if (DEVANAGARI_REGEX.containsMatchIn(text)) {
      return "hi-IN"
    }
    if (BENGALI_ASSAMESE_REGEX.containsMatchIn(text)) {
      return if (ASSAMESE_UNIQUE_REGEX.containsMatchIn(text) ||
        selectedOption == VoiceLanguageOption.ASSAMESE
      ) {
        "as-IN"
      } else {
        "bn-IN"
      }
    }
    if (SPANISH_DIACRITICS_REGEX.containsMatchIn(text)) {
      return "es-ES"
    }

    selectedOption.bcp47Tag?.let { return it }

    if (HINGLISH_WORDS_REGEX.containsMatchIn(text)) {
      return "en-IN"
    }

    val defaultTag = Locale.getDefault().toLanguageTag()
    return when {
      defaultTag.startsWith("hi", ignoreCase = true) -> "hi-IN"
      defaultTag.startsWith("as", ignoreCase = true) -> "as-IN"
      defaultTag.startsWith("bn", ignoreCase = true) -> "bn-IN"
      defaultTag.startsWith("es", ignoreCase = true) -> "es-ES"
      else -> "en-IN"
    }
  }

  fun sanitizeTextForSpeech(rawText: String): String {
    return rawText
      .replace(Regex("```[\\s\\S]*?```"), " ")
      .replace(Regex("\\*\\*|__|`|#+"), "")
      .replace(Regex("https?://\\S+"), "")
      .replace(Regex("[•✓⚠️⚕️]+"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
  }
}

class VesperTtsManager(private val context: Context) {
  private var tts: TextToSpeech? = null
  private var isReady = false
  private var pendingSpeech: Triple<String, String, VoiceLanguageOption>? = null

  private val _speakingMessageId = MutableStateFlow<String?>(null)
  val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

  private fun ensureInitialized() {
    if (tts != null) return
    tts =
      TextToSpeech(context.applicationContext) { status ->
        isReady = status == TextToSpeech.SUCCESS
        if (isReady) {
          tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
              override fun onStart(utteranceId: String?) = Unit

              override fun onDone(utteranceId: String?) {
                if (_speakingMessageId.value == utteranceId) {
                  _speakingMessageId.value = null
                }
              }

              @Deprecated("Deprecated in Java")
              override fun onError(utteranceId: String?) {
                if (_speakingMessageId.value == utteranceId) {
                  _speakingMessageId.value = null
                }
              }

              override fun onError(utteranceId: String?, errorCode: Int) {
                if (_speakingMessageId.value == utteranceId) {
                  _speakingMessageId.value = null
                }
              }
            },
          )
          pendingSpeech?.let { (msgId, text, opt) ->
            pendingSpeech = null
            speakInternal(msgId, text, opt)
          }
        } else {
          _speakingMessageId.value = null
        }
      }
  }

  fun speak(
    messageId: String,
    text: String,
    selectedLanguage: VoiceLanguageOption,
  ) {
    val clean = VesperVoiceLanguageDetector.sanitizeTextForSpeech(text)
    if (clean.isEmpty()) return

    _speakingMessageId.value = messageId
    ensureInitialized()

    if (!isReady) {
      pendingSpeech = Triple(messageId, clean, selectedLanguage)
      return
    }
    speakInternal(messageId, clean, selectedLanguage)
  }

  fun stop() {
    pendingSpeech = null
    _speakingMessageId.value = null
    runCatching { tts?.stop() }
  }

  fun shutdown() {
    stop()
    runCatching { tts?.shutdown() }
    tts = null
    isReady = false
  }

  private fun speakInternal(
    messageId: String,
    cleanText: String,
    selectedLanguage: VoiceLanguageOption,
  ) {
    val engine = tts ?: return
    val targetTag = VesperVoiceLanguageDetector.detectTtsLanguageTag(cleanText, selectedLanguage)
    val targetLocale = Locale.forLanguageTag(targetTag)

    val langSupport = engine.isLanguageAvailable(targetLocale)
    if (langSupport >= TextToSpeech.LANG_AVAILABLE) {
      engine.language = targetLocale
    } else if (targetTag == "as-IN") {
      // Fallback gracefully if device lacks Assamese pack
      val bnLocale = Locale.forLanguageTag("bn-IN")
      if (engine.isLanguageAvailable(bnLocale) >= TextToSpeech.LANG_AVAILABLE) {
        engine.language = bnLocale
      } else {
        engine.language = Locale.forLanguageTag("en-IN")
      }
    } else {
      engine.language = Locale.forLanguageTag("en-IN")
    }

    selectBestNativeVoice(engine, engine.language ?: targetLocale)?.let { bestVoice ->
      runCatching { engine.voice = bestVoice }
    }

    engine.setSpeechRate(1.0f)
    engine.setPitch(1.0f)

    val params = Bundle()
    engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, messageId)
  }

  internal fun selectBestNativeVoice(engine: TextToSpeech, targetLocale: Locale): Voice? {
    val voices = runCatching { engine.voices }.getOrNull().orEmpty()
    if (voices.isEmpty()) return null

    val targetLang = targetLocale.language.lowercase()
    val targetCountry = targetLocale.country.lowercase()

    return voices
      .filter { it.locale != null && it.locale.language.equals(targetLang, ignoreCase = true) }
      .sortedWith(
        compareByDescending<Voice> {
          it.locale.country.equals(targetCountry, ignoreCase = true)
        }.thenByDescending { !it.isNetworkConnectionRequired }
          .thenByDescending { it.quality },
      )
      .firstOrNull()
  }
}
